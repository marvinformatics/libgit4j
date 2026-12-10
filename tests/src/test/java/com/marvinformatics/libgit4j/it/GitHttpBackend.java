package com.marvinformatics.libgit4j.it;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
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
import java.util.concurrent.atomic.AtomicInteger;

final class GitHttpBackend implements AutoCloseable {

  private final Path projectRoot;
  private final Path stderrLog;
  private final HttpServer server;
  private final List<String> requests = new CopyOnWriteArrayList<>();
  private final List<String> gitProtocolHeaders = new CopyOnWriteArrayList<>();
  private final Map<String, String> protectedRepositories = new ConcurrentHashMap<>();
  private final AtomicInteger unauthorized = new AtomicInteger();
  private final AtomicInteger failures = new AtomicInteger();

  GitHttpBackend(Path projectRoot, Path stderrLog) throws IOException {
    this.projectRoot = projectRoot;
    this.stderrLog = stderrLog;
    server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
    server.createContext("/", this::handle);
    server.start();
  }

  String url(String repository) {
    return "http://127.0.0.1:" + server.getAddress().getPort() + "/" + repository;
  }

  List<String> requests() {
    return List.copyOf(requests);
  }

  List<String> gitProtocolHeaders(String repository) {
    return gitProtocolHeaders.stream().filter(header -> header.startsWith("/" + repository + "/")).toList();
  }

  @Override
  public void close() {
    server.stop(0);
  }

  void requireBasicAuth(String repository, String username, String password) {
    String token =
        Base64.getEncoder()
            .encodeToString((username + ":" + password).getBytes(StandardCharsets.UTF_8));
    protectedRepositories.put("/" + repository + "/", "Basic " + token);
  }

  int unauthorizedResponses() {
    return unauthorized.get();
  }

  void failNextRequests(int count) {
    failures.set(count);
  }

  private void handle(HttpExchange exchange) throws IOException {
    String query = exchange.getRequestURI().getRawQuery();
    String path = exchange.getRequestURI().getPath();
    requests.add(exchange.getRequestMethod() + " " + path + (query == null ? "" : "?" + query));
    if (failures.getAndUpdate(remaining -> Math.max(remaining - 1, 0)) > 0) {
      exchange.sendResponseHeaders(503, -1);
      exchange.close();
      return;
    }
    for (Map.Entry<String, String> entry : protectedRepositories.entrySet()) {
      if (path.startsWith(entry.getKey())
          && !entry.getValue().equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
        unauthorized.incrementAndGet();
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
    } finally {
      process.destroy();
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
