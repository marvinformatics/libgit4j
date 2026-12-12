package com.marvinformatics.libgit4j.it;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.Phaser;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import javax.net.ssl.SSLContext;

/**
 * Serves the repositories under a project root with {@code git http-backend} on two origins (two
 * ports of 127.0.0.1), optionally behind basic auth, injected failures or redirects.
 *
 * <p>{@code /redirect/<path>} answers 302 to {@code <path>} on the same origin, {@code
 * /redirect-off-site/<path>} to {@code <path>} on the other origin, named {@code localhost} so the
 * redirect changes the host.
 */
final class GitHttpBackend implements AutoCloseable {

  private static final String REDIRECT = "/redirect/";
  private static final String REDIRECT_OFF_SITE = "/redirect-off-site/";

  private final Path projectRoot;
  private final Path stderrLog;
  private final HttpServer server;
  private final HttpServer otherServer;
  private final List<HttpServer> httpsServers = new CopyOnWriteArrayList<>();
  private final List<String> requests = new CopyOnWriteArrayList<>();
  private final List<String> authorizedRequests = new CopyOnWriteArrayList<>();
  private final List<String> gitProtocolHeaders = new CopyOnWriteArrayList<>();
  private final Map<String, String> expectedAuthorizationByPathPrefix = new ConcurrentHashMap<>();
  private final AtomicInteger unauthorizedResponseCount = new AtomicInteger();
  private final AtomicInteger remainingRequestsToFail = new AtomicInteger();
  private final Phaser inFlight = new Phaser(1);
  private volatile boolean closing;

  GitHttpBackend(Path projectRoot, Path stderrLog) throws IOException {
    this.projectRoot = projectRoot;
    this.stderrLog = stderrLog;
    server = start();
    otherServer = start();
  }

  private HttpServer start() throws IOException {
    return serve(HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0));
  }

  private HttpServer serve(HttpServer started) {
    started.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
    started.createContext("/", this::handle);
    started.start();
    return started;
  }

  String httpsUrl(SSLContext tls, String repository) throws IOException {
    HttpsServer https = HttpsServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    https.setHttpsConfigurator(new HttpsConfigurator(tls));
    httpsServers.add(serve(https));
    return "https://127.0.0.1:" + https.getAddress().getPort() + "/" + repository;
  }

  /** Serves {@code lfs} at {@code <url(repository)>/info/lfs}, where git-lfs looks by default. */
  void serveLfs(String repository, HttpHandler lfs) {
    server.createContext("/" + repository + "/info/lfs", lfs);
  }

  String url(String repository) {
    return origin(server) + "/" + repository;
  }

  String otherOrigin() {
    return origin(otherServer);
  }

  String otherOriginUrl(String repository) {
    return otherOrigin() + "/" + repository;
  }

  String redirectUrl(String repository) {
    return origin(server) + REDIRECT + repository;
  }

  String offSiteRedirectUrl(String repository) {
    return origin(server) + REDIRECT_OFF_SITE + repository;
  }

  List<String> requests() {
    return List.copyOf(requests);
  }

  /** Returns the origin and path of every request that carried an {@code Authorization} header. */
  List<String> authorizedRequests() {
    return List.copyOf(authorizedRequests);
  }

  private static String origin(HttpServer server) {
    return "http://127.0.0.1:" + server.getAddress().getPort();
  }

  List<String> requestsWithGitProtocolHeader(String repository) {
    return gitProtocolHeaders.stream().filter(header -> header.startsWith("/" + repository + "/")).toList();
  }

  @Override
  public void close() {
    closing = true;
    server.stop(0);
    otherServer.stop(0);
    httpsServers.forEach(https -> https.stop(0));
    try {
      inFlight.awaitAdvanceInterruptibly(inFlight.arrive(), 1, TimeUnit.MINUTES);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Interrupted waiting for git http-backend to exit", e);
    } catch (TimeoutException e) {
      throw new IllegalStateException("git http-backend still serving a request a minute after closing", e);
    }
  }

  void requireBasicAuth(String repository, String username, String password) {
    String token =
        Base64.getEncoder()
            .encodeToString((username + ":" + password).getBytes(StandardCharsets.UTF_8));
    expectedAuthorizationByPathPrefix.put("/" + repository + "/", "Basic " + token);
  }

  int unauthorizedResponseCount() {
    return unauthorizedResponseCount.get();
  }

  void respondServiceUnavailableToNextRequests(int count) {
    remainingRequestsToFail.set(count);
  }

  private void handle(HttpExchange exchange) throws IOException {
    inFlight.register();
    try {
      if (closing) {
        exchange.sendResponseHeaders(503, -1);
        exchange.close();
        return;
      }
      serve(exchange);
    } finally {
      inFlight.arriveAndDeregister();
    }
  }

  private void serve(HttpExchange exchange) throws IOException {
    String query = exchange.getRequestURI().getRawQuery();
    String path = exchange.getRequestURI().getPath();
    String suffix = query == null ? "" : "?" + query;
    requests.add(exchange.getRequestMethod() + " " + path + suffix);
    String origin = "http://127.0.0.1:" + exchange.getLocalAddress().getPort();
    if (exchange.getRequestHeaders().containsKey("Authorization")) {
      authorizedRequests.add(origin + path);
    }
    if (remainingRequestsToFail.getAndUpdate(remaining -> Math.max(remaining - 1, 0)) > 0) {
      exchange.sendResponseHeaders(503, -1);
      exchange.close();
      return;
    }
    if (path.startsWith(REDIRECT) || path.startsWith(REDIRECT_OFF_SITE)) {
      boolean offSite = path.startsWith(REDIRECT_OFF_SITE);
      String target = offSite ? "http://localhost:" + otherServer.getAddress().getPort() : origin;
      String rest = path.substring((offSite ? REDIRECT_OFF_SITE : REDIRECT).length() - 1);
      exchange.getResponseHeaders().add("Location", target + rest + suffix);
      exchange.sendResponseHeaders(302, -1);
      exchange.close();
      return;
    }
    for (Map.Entry<String, String> entry : expectedAuthorizationByPathPrefix.entrySet()) {
      if (path.startsWith(entry.getKey())
          && !entry.getValue().equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
        unauthorizedResponseCount.incrementAndGet();
        exchange.getResponseHeaders().add("WWW-Authenticate", "Basic realm=\"libgit4j\"");
        exchange.sendResponseHeaders(401, -1);
        exchange.close();
        return;
      }
    }
    String gitProtocol = exchange.getRequestHeaders().getFirst("Git-Protocol");
    if (gitProtocol != null) {
      gitProtocolHeaders.add(path + " " + gitProtocol);
    }

    ProcessBuilder builder = new ProcessBuilder("git", "http-backend");
    Map<String, String> env = builder.environment();
    env.put("GIT_PROJECT_ROOT", projectRoot.toString());
    env.putAll(GitCli.isolatedEnv());
    env.put("GIT_HTTP_EXPORT_ALL", "1");
    env.put("REQUEST_METHOD", exchange.getRequestMethod());
    env.put("PATH_INFO", exchange.getRequestURI().getPath());
    env.put("QUERY_STRING", query == null ? "" : query);
    env.put("REMOTE_ADDR", "127.0.0.1");
    String contentType = exchange.getRequestHeaders().getFirst("Content-Type");
    if (contentType != null) {
      env.put("CONTENT_TYPE", contentType);
    }
    if (gitProtocol != null) {
      env.put("GIT_PROTOCOL", gitProtocol);
    }
    builder.redirectError(ProcessBuilder.Redirect.appendTo(stderrLog.toFile()));
    Process process = builder.start();

    Thread.startVirtualThread(() -> pipeRequestBody(exchange.getRequestBody(), process));

    try (InputStream cgiOut = new BufferedInputStream(process.getInputStream());
        OutputStream body = respond(exchange, cgiOut)) {
      cgiOut.transferTo(body);
    } catch (IOException | RuntimeException e) {
      process.descendants().forEach(ProcessHandle::destroyForcibly);
      process.destroyForcibly();
      throw e;
    } finally {
      awaitExit(process);
    }
  }

  private static void awaitExit(Process process) {
    try {
      process.waitFor();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      process.destroyForcibly();
    }
  }

  private static void pipeRequestBody(InputStream requestBody, Process process) {
    try (InputStream in = requestBody;
        OutputStream stdin = process.getOutputStream()) {
      in.transferTo(stdin);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static OutputStream respond(HttpExchange exchange, InputStream cgiOut)
      throws IOException {
    int status = 200;
    String line;
    while (!(line = readHeaderLine(cgiOut)).isEmpty()) {
      int colon = line.indexOf(':');
      String name = line.substring(0, colon).trim();
      String value = line.substring(colon + 1).trim();
      if (name.equalsIgnoreCase("Status")) {
        status = Integer.parseInt(value.substring(0, 3));
      } else {
        exchange.getResponseHeaders().add(name, value);
      }
    }
    exchange.sendResponseHeaders(status, 0);
    return exchange.getResponseBody();
  }

  private static String readHeaderLine(InputStream in) throws IOException {
    ByteArrayOutputStream line = new ByteArrayOutputStream();
    int b;
    while ((b = in.read()) != -1 && b != '\n') {
      if (b != '\r') {
        line.write(b);
      }
    }
    return line.toString(StandardCharsets.ISO_8859_1);
  }
}
