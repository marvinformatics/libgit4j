package com.marvinformatics.libgit4j.lfs;

import com.google.gson.FieldNamingPolicy;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.marvinformatics.libgit4j.Config;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.lfs.BatchApi.Action;
import com.marvinformatics.libgit4j.lfs.BatchApi.BatchObject;
import com.marvinformatics.libgit4j.lfs.BatchApi.BatchRequest;
import com.marvinformatics.libgit4j.lfs.BatchApi.BatchResponse;
import com.marvinformatics.libgit4j.lfs.BatchApi.LfsObject;
import com.marvinformatics.libgit4j.lfs.BatchApi.ObjectError;
import feign.Feign;
import feign.FeignException;
import feign.Request;
import feign.Response;
import feign.Retryer;
import feign.codec.Encoder;
import feign.gson.GsonDecoder;
import feign.gson.GsonEncoder;
import feign.http2client.Http2Client;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.PasswordAuthentication;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * Talks to one Git LFS server: batch requests on its endpoint, then the basic transfer adapter's
 * downloads, uploads and verifications. It acts only on the objects it asked for, as the request
 * named them, so no server answer can make it read or write another file. Credentials go only to
 * URLs of the origin the Git operation sent them to; a request that carries them never follows a
 * redirect.
 */
final class LfsClient {

  static final long MAX_UPLOAD_SIZE = Integer.MAX_VALUE - 8;
  static final long DEFAULT_ACTIVITY_TIMEOUT_SECONDS = 60;
  static final int BATCH_SIZE = 100;
  private static final long SLOWEST_UPLOAD_BYTES_PER_SECOND = 64 * 1024;

  private static final String AUTHORIZATION = "Authorization";
  private static final List<String> BASIC_TRANSFER = List.of("basic");
  private static final int MAX_ERROR_BODY = 4096;
  private static final String FEIGN_STREAMING_ISSUE = "https://github.com/OpenFeign/feign/issues/2734";
  private static final Pattern URL = Pattern.compile("[A-Za-z][A-Za-z0-9+.-]*:/|/[^\\s/]+/|[?#]");
  private static final Gson GSON =
      new GsonBuilder().setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES).create();
  private static final Http2Client HTTP = new Http2Client();
  private static final Encoder JSON = new GsonEncoder(GSON);

  private final BatchApi api;
  private final String endpoint;
  private final Duration activityTimeout;
  private final Function<String, Optional<PasswordAuthentication>> credentials;

  /**
   * The client for {@code repository}'s LFS server of the remote named {@code remoteName}, or at
   * {@code remoteUrl}, with git-lfs's {@code lfs.activitytimeout} in seconds, {@value
   * #DEFAULT_ACTIVITY_TIMEOUT_SECONDS} by default.
   */
  static LfsClient forRemote(
      Repository repository,
      Optional<String> remoteName,
      String remoteUrl,
      Function<String, Optional<PasswordAuthentication>> credentials)
      throws IOException {
    String endpoint = Endpoint.resolve(repository, remoteName, remoteUrl);
    Optional<String> configured;
    try (Config config = repository.config()) {
      configured = config.get("lfs.activitytimeout");
    }
    long seconds = DEFAULT_ACTIVITY_TIMEOUT_SECONDS;
    if (configured.isPresent()) {
      try {
        seconds = Long.parseLong(configured.get().trim());
      } catch (NumberFormatException e) {
        seconds = 0;
      }
      if (seconds <= 0) {
        throw new IOException("lfs.activitytimeout must be a positive number of seconds: " + configured.get());
      }
    }
    return new LfsClient(endpoint, Duration.ofSeconds(seconds), credentials);
  }

  LfsClient(
      String endpoint,
      Duration activityTimeout,
      Function<String, Optional<PasswordAuthentication>> credentials) {
    this.endpoint = endpoint;
    this.activityTimeout = activityTimeout;
    this.credentials = credentials;
    this.api =
        Feign.builder()
            .client(HTTP)
            .encoder(
                (object, type, template) -> {
                  if (object instanceof byte[] content) {
                    template.body(content, null);
                  } else {
                    JSON.encode(object, type, template);
                  }
                })
            .decoder(new GsonDecoder(GSON))
            .errorDecoder((methodKey, response) -> new UncheckedIOException(failure(response)))
            .retryer(Retryer.NEVER_RETRY)
            .target(BatchApi.class, endpoint);
  }

  /** Downloads {@code pointer}'s object into {@code store}, once its SHA-256 and size match. */
  void download(Pointer pointer, LocalStore store) throws IOException {
    Action action = action(batch("download", List.of(pointer)).get(pointer), "download")
        .orElseThrow(() -> new IOException("Git LFS server gave no download for object " + pointer.oid()));
    URI href = httpHrefNamingOnlyTheObject(action, pointer);
    Map<String, String> headers = headers(action);
    try (Response response = call(() -> api.download(href, headers, options(headers)));
        InputStream body = response.body() == null ? InputStream.nullInputStream() : response.body().asInputStream()) {
      if (response.status() / 100 != 2) {
        throw failure(response);
      }
      store.insert(pointer, out -> LocalStore.copyHashing(body, out, pointer));
    }
  }

  /**
   * Uploads every object of {@code pointers} the server does not have yet, from {@code store}, in
   * batches of {@value #BATCH_SIZE} objects, git-lfs's default {@code lfs.transfer.batchSize}.
   */
  void upload(List<Pointer> pointers, LocalStore store) throws IOException {
    for (int start = 0; start < pointers.size(); start += BATCH_SIZE) {
      uploadBatch(pointers.subList(start, Math.min(start + BATCH_SIZE, pointers.size())), store);
    }
  }

  private void uploadBatch(List<Pointer> pointers, LocalStore store) throws IOException {
    for (Map.Entry<Pointer, BatchObject> entry : batch("upload", pointers).entrySet()) {
      Pointer pointer = entry.getKey();
      Optional<Action> upload = action(entry.getValue(), "upload");
      if (upload.isEmpty()) {
        continue;
      }
      if (!store.contains(pointer)) {
        throw new IOException("Git LFS object " + pointer.oid() + " is not in the local store, so it cannot be pushed");
      }
      if (Files.size(store.path(pointer.oid())) > MAX_UPLOAD_SIZE) {
        throw new IOException(
            "Git LFS object " + pointer.oid() + " is " + pointer.size() + " bytes; libgit4j-lfs uploads at most "
                + MAX_UPLOAD_SIZE + " bytes, as Feign sends a request body from one byte array ("
                + FEIGN_STREAMING_ISSUE + ")");
      }
      URI uploadHref = httpHrefNamingOnlyTheObject(upload.get(), pointer);
      Optional<Action> verify = action(entry.getValue(), "verify");
      Optional<URI> verifyHref =
          verify.isPresent() ? Optional.of(httpHrefNamingOnlyTheObject(verify.get(), pointer)) : Optional.empty();
      Map<String, String> uploadHeaders = headers(upload.get());
      byte[] content = Files.readAllBytes(store.path(pointer.oid()));
      Duration uploadTimeout = activityTimeout.plusSeconds(content.length / SLOWEST_UPLOAD_BYTES_PER_SECOND);
      call(() -> {
        api.upload(uploadHref, uploadHeaders, content, options(uploadHeaders, uploadTimeout));
        return null;
      });
      if (verify.isPresent()) {
        Map<String, String> verifyHeaders = headers(verify.get());
        LfsObject verified = new LfsObject(pointer.oid(), pointer.size());
        call(() -> {
          api.verify(verifyHref.get(), verifyHeaders, verified, options(verifyHeaders));
          return null;
        });
      }
    }
  }

  /**
   * The server's answer for each of {@code pointers}, keyed by the pointer as requested.
   *
   * @throws IOException if the server reports an error for one, leaves one out, or answers for an
   *     object, or a size, that was not asked for
   */
  private Map<Pointer, BatchObject> batch(String operation, List<Pointer> pointers) throws IOException {
    List<LfsObject> objects = pointers.stream().map(p -> new LfsObject(p.oid(), p.size())).toList();
    Map<String, String> headers = new HashMap<>();
    credentials.apply(endpoint).ifPresent(login -> headers.put(AUTHORIZATION, basic(login)));
    BatchRequest request = new BatchRequest(operation, BASIC_TRANSFER, objects, "sha256");
    BatchResponse response = call(() -> api.batch(headers, request, options(headers)));
    if (response == null || response.objects() == null) {
      throw new IOException("Git LFS server answered the " + operation + " batch request without objects");
    }
    Set<Pointer> requested = Set.copyOf(pointers);
    Map<Pointer, BatchObject> answers = new LinkedHashMap<>();
    for (BatchObject object : response.objects()) {
      Pointer answered = new Pointer(object.oid(), object.size());
      if (!requested.contains(answered)) {
        throw new IOException(
            "Git LFS server answered the " + operation + " batch request for an object it was not asked for");
      }
      ObjectError error = object.error();
      if (error != null) {
        throw new IOException(
            "Git LFS server cannot " + operation + " object " + object.oid() + ": " + error.code() + " "
                + error.message());
      }
      answers.put(answered, object);
    }
    for (Pointer pointer : pointers) {
      if (!answers.containsKey(pointer)) {
        throw new IOException(
            "Git LFS server left object " + pointer.oid() + " out of its answer to the " + operation
                + " batch request");
      }
    }
    return answers;
  }

  private <T> T call(FeignCall<T> request) throws IOException {
    try {
      return request.run();
    } catch (UncheckedIOException e) {
      throw e.getCause();
    } catch (FeignException e) {
      Throwable reason = e.getCause() != null ? e.getCause() : e;
      Optional<String> origin = origin(e.request() != null ? e.request().url() : endpoint).or(() -> origin(endpoint));
      String message = reason.getMessage();
      throw new IOException(
          "cannot reach the Git LFS server" + origin.map(at -> " at " + at).orElse("") + ": "
              + reason.getClass().getName() + (message == null || URL.matcher(message).find() ? "" : ": " + message),
          new IOException(reason.getClass().getName() + (e.status() > 0 ? ", HTTP " + e.status() : "")));
    } catch (IllegalArgumentException e) {
      throw new IOException(
          "cannot send a request to the Git LFS server" + origin(endpoint).map(at -> " at " + at).orElse("") + ": "
              + e.getClass().getName());
    }
  }

  private static URI httpHrefNamingOnlyTheObject(Action action, Pointer pointer) throws IOException {
    Optional<URI> href = Optional.ofNullable(action.href()).flatMap(LfsClient::parseUri);
    String scheme = href.map(URI::getScheme).orElse("");
    if (("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme)) && href.get().getHost() != null) {
      return href.get();
    }
    throw new IOException("Git LFS server gave an invalid href for object " + pointer.oid());
  }

  private static Optional<URI> parseUri(String text) {
    try {
      return Optional.of(new URI(text));
    } catch (URISyntaxException e) {
      return Optional.empty();
    }
  }

  /** The scheme, host and port of {@code url}, never its user info, path or query. */
  static Optional<String> origin(String url) {
    try {
      URI uri = new URI(url);
      if (uri.getScheme() == null || uri.getHost() == null) {
        return Optional.empty();
      }
      return Optional.of(uri.getScheme() + "://" + uri.getHost() + (uri.getPort() < 0 ? "" : ":" + uri.getPort()));
    } catch (URISyntaxException e) {
      return Optional.empty();
    }
  }

  @FunctionalInterface
  private interface FeignCall<T> {
    T run() throws IOException;
  }

  private static Optional<Action> action(BatchObject object, String name) {
    return Optional.ofNullable(object.actions()).map(actions -> actions.get(name));
  }

  private Map<String, String> headers(Action action) {
    Map<String, String> headers = new HashMap<>(action.header() == null ? Map.of() : action.header());
    if (headers.keySet().stream().noneMatch(AUTHORIZATION::equalsIgnoreCase)) {
      credentials.apply(action.href()).ifPresent(login -> headers.put(AUTHORIZATION, basic(login)));
    }
    return headers;
  }

  private Request.Options options(Map<String, String> headers) {
    return options(headers, activityTimeout);
  }

  private static Request.Options options(Map<String, String> headers, Duration timeout) {
    boolean authorized = headers.keySet().stream().anyMatch(AUTHORIZATION::equalsIgnoreCase);
    return new Request.Options(10, TimeUnit.SECONDS, timeout.toMillis(), TimeUnit.MILLISECONDS, !authorized);
  }

  private static String basic(PasswordAuthentication login) {
    String pair = login.getUserName() + ":" + new String(login.getPassword());
    return "Basic " + Base64.getEncoder().encodeToString(pair.getBytes(StandardCharsets.UTF_8));
  }

  private static IOException failure(Response response) {
    String message = "";
    if (response.body() != null) {
      try (InputStream body = response.body().asInputStream()) {
        String text = new String(body.readNBytes(MAX_ERROR_BODY), StandardCharsets.UTF_8);
        ErrorBody error = GSON.fromJson(text, ErrorBody.class);
        message = error != null && error.message() != null ? ": " + error.message() : "";
      } catch (IOException | JsonParseException e) {
        message = "";
      }
    }
    String hint = response.status() == 401 ? " (credentials missing or rejected)" : "";
    return new IOException(
        "Git LFS server answered " + response.status() + " to " + response.request().httpMethod() + hint + message);
  }

  private record ErrorBody(String message) {}
}
