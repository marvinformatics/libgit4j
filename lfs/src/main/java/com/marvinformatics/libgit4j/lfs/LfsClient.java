package com.marvinformatics.libgit4j.lfs;

import com.google.gson.FieldNamingPolicy;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

/**
 * Talks to one Git LFS server: batch requests on its endpoint, then the basic transfer adapter's
 * downloads, uploads and verifications. Credentials go only to URLs of the origin the Git operation
 * sent them to; a request that carries them never follows a redirect.
 */
final class LfsClient {

  private static final String AUTHORIZATION = "Authorization";
  private static final List<String> BASIC_TRANSFER = List.of("basic");
  private static final int MAX_ERROR_BODY = 4096;
  private static final Gson GSON =
      new GsonBuilder().setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES).create();

  private final BatchApi api;
  private final String endpoint;
  private final Function<String, Optional<PasswordAuthentication>> credentials;

  LfsClient(String endpoint, Function<String, Optional<PasswordAuthentication>> credentials) {
    this.endpoint = endpoint;
    this.credentials = credentials;
    Encoder json = new GsonEncoder(GSON);
    this.api =
        Feign.builder()
            .client(new Http2Client())
            .encoder(
                (object, type, template) -> {
                  if (object instanceof byte[] content) {
                    template.body(content, null);
                  } else {
                    json.encode(object, type, template);
                  }
                })
            .decoder(new GsonDecoder(GSON))
            .errorDecoder((methodKey, response) -> new UncheckedIOException(failure(response)))
            .retryer(Retryer.NEVER_RETRY)
            .target(BatchApi.class, endpoint);
  }

  /** Downloads {@code pointer}'s object into {@code store}. */
  void download(Pointer pointer, LocalStore store) throws IOException {
    Action action = action(batch("download", List.of(pointer)).getFirst(), "download")
        .orElseThrow(() -> new IOException("Git LFS server gave no download for object " + pointer.oid()));
    Map<String, String> headers = headers(action);
    try (Response response = call(() -> api.download(URI.create(action.href()), headers, options(headers)));
        InputStream body = response.body() == null ? InputStream.nullInputStream() : response.body().asInputStream()) {
      if (response.status() / 100 != 2) {
        throw failure(response);
      }
      store.insert(pointer, out -> LocalStore.copyHashing(body, out));
    }
  }

  private static <T> T call(FeignCall<T> request) throws IOException {
    try {
      return request.run();
    } catch (UncheckedIOException e) {
      throw e.getCause();
    } catch (FeignException e) {
      throw new IOException("cannot reach the Git LFS server", e);
    }
  }

  @FunctionalInterface
  private interface FeignCall<T> {
    T run() throws IOException;
  }

  /** Uploads every object of {@code pointers} the server does not have yet, from {@code store}. */
  void upload(List<Pointer> pointers, LocalStore store) throws IOException {
    for (BatchObject object : batch("upload", pointers)) {
      Optional<Action> upload = action(object, "upload");
      if (upload.isEmpty()) {
        continue;
      }
      Pointer pointer = new Pointer(object.oid(), object.size());
      if (!store.contains(pointer)) {
        throw new IOException("Git LFS object " + pointer.oid() + " is not in the local store, so it cannot be pushed");
      }
      Map<String, String> uploadHeaders = headers(upload.get());
      byte[] content = Files.readAllBytes(store.path(pointer.oid()));
      call(() -> {
        api.upload(URI.create(upload.get().href()), uploadHeaders, content, options(uploadHeaders));
        return null;
      });
      Optional<Action> verify = action(object, "verify");
      if (verify.isPresent()) {
        Map<String, String> verifyHeaders = headers(verify.get());
        LfsObject verified = new LfsObject(pointer.oid(), pointer.size());
        call(() -> {
          api.verify(URI.create(verify.get().href()), verifyHeaders, verified, options(verifyHeaders));
          return null;
        });
      }
    }
  }

  private List<BatchObject> batch(String operation, List<Pointer> pointers) throws IOException {
    List<LfsObject> objects = pointers.stream().map(p -> new LfsObject(p.oid(), p.size())).toList();
    Map<String, String> headers = new HashMap<>();
    credentials.apply(endpoint).ifPresent(login -> headers.put(AUTHORIZATION, basic(login)));
    BatchRequest request = new BatchRequest(operation, BASIC_TRANSFER, objects, "sha256");
    BatchResponse response = call(() -> api.batch(headers, request, options(headers)));
    if (response == null || response.objects() == null) {
      throw new IOException("Git LFS server answered the " + operation + " batch request without objects");
    }
    for (BatchObject object : response.objects()) {
      ObjectError error = object.error();
      if (error != null) {
        throw new IOException(
            "Git LFS server cannot " + operation + " object " + object.oid() + ": " + error.code() + " "
                + error.message());
      }
    }
    return response.objects();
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

  private static Request.Options options(Map<String, String> headers) {
    boolean authorized = headers.keySet().stream().anyMatch(AUTHORIZATION::equalsIgnoreCase);
    return new Request.Options(10, TimeUnit.SECONDS, 60, TimeUnit.SECONDS, !authorized);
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
