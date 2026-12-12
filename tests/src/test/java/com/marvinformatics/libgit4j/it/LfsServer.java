package com.marvinformatics.libgit4j.it;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A minimal Git LFS server: the batch API with the basic transfer adapter, keeping objects in memory.
 * It serves on its own port of 127.0.0.1 or, through {@link GitHttpBackend#serveLfs}, under a
 * repository's {@code /info/lfs} on the Git server's origin; optionally behind basic auth.
 */
final class LfsServer implements HttpHandler, AutoCloseable {

  private static final Pattern OBJECT =
      Pattern.compile("\\{\\s*\"oid\"\\s*:\\s*\"([0-9a-f]{64})\"\\s*,\\s*\"size\"\\s*:\\s*(\\d+)\\s*}");
  private static final Pattern OPERATION = Pattern.compile("\"operation\"\\s*:\\s*\"(\\w+)\"");
  private static final String MEDIA_TYPE = "application/vnd.git-lfs+json";

  private final Map<String, byte[]> objects = new ConcurrentHashMap<>();
  private final List<String> requests = new CopyOnWriteArrayList<>();
  private final List<String> authorizedRequests = new CopyOnWriteArrayList<>();
  private volatile String expectedAuthorization;
  private volatile int batchStatus = 200;
  private volatile String foreignOid;
  private volatile long foreignSize;
  private volatile boolean corruptDownloads;
  private volatile boolean padDownloadsEndlessly;
  private volatile boolean redirectDownloads;
  private final Map<String, String> givenHrefs = new ConcurrentHashMap<>();
  private volatile String uploadHeaderJson = "yes";
  private volatile Duration uploadDelay = Duration.ZERO;
  private volatile Duration batchDelay = Duration.ZERO;
  private final List<Integer> batchSizes = new CopyOnWriteArrayList<>();
  private HttpServer server;

  /** Serves on a port of its own and returns its endpoint URL. */
  String start() throws IOException {
    server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
    server.createContext("/lfs", this);
    server.start();
    return "http://127.0.0.1:" + server.getAddress().getPort() + "/lfs";
  }

  void requireBasicAuth(String username, String password) {
    expectedAuthorization =
        "Basic " + Base64.getEncoder().encodeToString((username + ":" + password).getBytes(StandardCharsets.UTF_8));
  }

  void answerBatchRequestsWith(int status) {
    batchStatus = status;
  }

  /** Answers every upload batch request with an upload action for this object too, as a hostile server would. */
  void answerUploadsAlsoFor(String oid, long size) {
    foreignOid = oid;
    foreignSize = size;
  }

  /** Serves each download with its first byte changed. */
  void corruptDownloads() {
    corruptDownloads = true;
  }

  /** Follows each download's content with zero bytes until the client hangs up. */
  void padDownloadsEndlessly() {
    padDownloadsEndlessly = true;
  }

  void giveHref(String operation, String href) {
    givenHrefs.put(operation, href);
  }

  void giveUploadHeaderJson(String jsonStringContent) {
    uploadHeaderJson = jsonStringContent;
  }

  void giveRealHref(String operation) {
    givenHrefs.remove(operation);
  }

  /** Gives download actions an {@code href} that answers 302 to the object's real one. */
  void redirectDownloads() {
    redirectDownloads = true;
  }

  /** Answers each upload only this long after reading its body. */
  void delayUploads(Duration delay) {
    uploadDelay = delay;
  }

  /** Answers each batch request only this long after reading it. */
  void delayBatches(Duration delay) {
    batchDelay = delay;
  }

  /** How many objects each batch request named, in order. */
  List<Integer> batchSizes() {
    return List.copyOf(batchSizes);
  }

  Map<String, byte[]> objects() {
    return objects;
  }

  /** The method and path of every request, such as {@code POST /repo.git/info/lfs/objects/batch upload}. */
  List<String> requests() {
    return List.copyOf(requests);
  }

  List<String> authorizedRequests() {
    return List.copyOf(authorizedRequests);
  }

  @Override
  public void close() {
    if (server != null) {
      server.stop(0);
    }
  }

  @Override
  public void handle(HttpExchange exchange) throws IOException {
    try (exchange) {
      String path = exchange.getRequestURI().getPath();
      String authorization = exchange.getRequestHeaders().getFirst("Authorization");
      if (authorization != null) {
        authorizedRequests.add(exchange.getRequestMethod() + " " + path);
      }
      if (expectedAuthorization != null && !expectedAuthorization.equals(authorization)) {
        requests.add(exchange.getRequestMethod() + " " + path + " 401");
        exchange.getResponseHeaders().add("WWW-Authenticate", "Basic realm=\"lfs\"");
        exchange.sendResponseHeaders(401, -1);
        return;
      }
      String base = path.substring(0, path.lastIndexOf("/objects/"));
      String origin = "http://127.0.0.1:" + exchange.getLocalAddress().getPort();
      if (path.endsWith("/objects/batch")) {
        batch(exchange, origin + base);
      } else if (path.endsWith("/verify")) {
        requests.add("POST " + path);
        exchange.sendResponseHeaders(objects.containsKey(oid(path, "/verify")) ? 200 : 404, -1);
      } else if (exchange.getRequestMethod().equals("PUT")) {
        requests.add("PUT " + path);
        byte[] body = exchange.getRequestBody().readAllBytes();
        pause(uploadDelay);
        objects.put(oid(path, ""), body);
        exchange.sendResponseHeaders(200, -1);
      } else if (path.contains("/objects/redirect/")) {
        requests.add("GET " + path);
        exchange.getResponseHeaders().add("Location", origin + base + "/objects/" + oid(path, ""));
        exchange.sendResponseHeaders(302, -1);
      } else {
        requests.add("GET " + path);
        byte[] content = objects.get(oid(path, ""));
        if (content == null) {
          exchange.sendResponseHeaders(404, -1);
          return;
        }
        if (corruptDownloads) {
          content = content.clone();
          content[0] ^= 1;
        }
        if (padDownloadsEndlessly) {
          exchange.sendResponseHeaders(200, 0);
          try (OutputStream body = exchange.getResponseBody()) {
            body.write(content);
            byte[] padding = new byte[64 * 1024];
            while (true) {
              body.write(padding);
            }
          } catch (IOException clientHungUp) {
            return;
          }
        }
        exchange.sendResponseHeaders(200, content.length);
        try (OutputStream body = exchange.getResponseBody()) {
          body.write(content);
        }
      }
    }
  }

  private void batch(HttpExchange exchange, String base) throws IOException {
    String request = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    Matcher operationMatcher = OPERATION.matcher(request);
    String operation = operationMatcher.find() ? operationMatcher.group(1) : "?";
    requests.add("POST " + exchange.getRequestURI().getPath() + " " + operation);
    pause(batchDelay);
    if (batchStatus != 200) {
      byte[] error = "{\"message\":\"batch refused by the test server\"}".getBytes(StandardCharsets.UTF_8);
      exchange.getResponseHeaders().add("Content-Type", MEDIA_TYPE);
      exchange.sendResponseHeaders(batchStatus, error.length);
      exchange.getResponseBody().write(error);
      return;
    }
    List<String> responses = new ArrayList<>();
    Matcher object = OBJECT.matcher(request);
    batchSizes.add((int) OBJECT.matcher(request).results().count());
    while (object.find()) {
      String oid = object.group(1);
      String size = object.group(2);
      String href = base + "/objects/" + oid;
      String actions;
      if (operation.equals("upload")) {
        actions =
            objects.containsKey(oid)
                ? ""
                : ",\"actions\":{\"upload\":{\"href\":\"" + givenHrefs.getOrDefault("upload", href)
                    + "\",\"header\":{\"X-Upload\":\"" + uploadHeaderJson + "\"}},"
                    + "\"verify\":{\"href\":\"" + givenHrefs.getOrDefault("verify", href + "/verify") + "\"}}";
      } else {
        String downloadHref = givenHrefs.getOrDefault(
            "download", redirectDownloads ? base + "/objects/redirect/" + oid : href);
        actions =
            objects.containsKey(oid)
                ? ",\"actions\":{\"download\":{\"href\":\"" + downloadHref + "\"}}"
                : ",\"error\":{\"code\":404,\"message\":\"Object does not exist\"}";
      }
      responses.add("{\"oid\":\"" + oid + "\",\"size\":" + size + actions + "}");
    }
    if (operation.equals("upload") && foreignOid != null) {
      responses.add(
          "{\"oid\":\"" + foreignOid.replace("\\", "\\\\") + "\",\"size\":" + foreignSize
              + ",\"actions\":{\"upload\":{\"href\":\"" + base + "/objects/foreign\"}}}");
    }
    byte[] body =
        ("{\"transfer\":\"basic\",\"objects\":[" + String.join(",", responses) + "]}").getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().add("Content-Type", MEDIA_TYPE);
    exchange.sendResponseHeaders(200, body.length);
    exchange.getResponseBody().write(body);
  }

  private static void pause(Duration delay) throws IOException {
    try {
      Thread.sleep(delay);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IOException("interrupted while delaying the answer", e);
    }
  }

  private static String oid(String path, String suffix) {
    String withoutSuffix = path.substring(0, path.length() - suffix.length());
    return withoutSuffix.substring(withoutSuffix.lastIndexOf('/') + 1);
  }
}
