package dev.ward.infrastructure.trust;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.zip.GZIPOutputStream;

/**
 * A loopback server that answers the documents a test registers, by path and a fragment of the
 * query, and 404 for anything else. It records every request target and the authorization header
 * of each request.
 */
final class StubServer {
  private static final int OK = 200;
  private static final int NOT_FOUND = 404;

  private final HttpServer server;
  private final List<Route> routes = new CopyOnWriteArrayList<>();
  private final List<String> requests = new CopyOnWriteArrayList<>();
  private final List<String> authorizations = new CopyOnWriteArrayList<>();

  private record Route(String path, String fragment, byte[] body, String lastModified) {}

  private StubServer(final HttpServer server) {
    this.server = server;
  }

  /** Starts a server on a free loopback port. */
  static StubServer start() throws IOException {
    final StubServer stub =
        new StubServer(
            HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        );
    stub.server.createContext("/", stub::answer);
    stub.server.start();
    return stub;
  }

  void stop() {
    server.stop(0);
  }

  String base() {
    return "http://localhost:" + server.getAddress().getPort();
  }

  /** Answers {@code body} for {@code path} whose query contains {@code fragment}. */
  StubServer on(final String path, final String fragment, final String body) {
    routes.add(new Route(path, fragment, body.getBytes(StandardCharsets.UTF_8), ""));
    return this;
  }

  /** Answers {@code body} for {@code path}, whatever the query. */
  StubServer on(final String path, final String body) {
    return on(path, "", body);
  }

  /** Answers a {@code Last-Modified} header, in HTTP date form, for {@code path}. */
  StubServer onModified(final String path, final String lastModified) {
    routes.add(new Route(path, "", new byte[0], lastModified));
    return this;
  }

  /** Answers {@code body} gzip-compressed for {@code path}. */
  StubServer onGzip(final String path, final String body) {
    final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try (GZIPOutputStream gzip = new GZIPOutputStream(bytes)) {
      gzip.write(body.getBytes(StandardCharsets.UTF_8));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    routes.add(new Route(path, "", bytes.toByteArray(), ""));
    return this;
  }

  /** The request targets (path and query) in the order they arrived. */
  List<String> requests() {
    return List.copyOf(requests);
  }

  /** The {@code Authorization} header of each request, empty text when absent. */
  List<String> authorizations() {
    return List.copyOf(authorizations);
  }

  private void answer(final HttpExchange exchange) throws IOException {
    final String path = exchange.getRequestURI().getRawPath();
    final String rawQuery = exchange.getRequestURI().getRawQuery();
    final String query = String.valueOf(rawQuery);
    requests.add(path + (rawQuery == null ? "" : "?" + query));
    final String authorization = exchange.getRequestHeaders().getFirst("Authorization");
    authorizations.add(authorization == null ? "" : authorization);
    respond(exchange, route(path, query));
  }

  private Route route(final String path, final String query) {
    return routes.stream()
        .filter(candidate -> candidate.path().equals(path) && query.contains(candidate.fragment()))
        .findFirst()
        .orElse(null);
  }

  private static void respond(final HttpExchange exchange, final Route route) throws IOException {
    final byte[] body = route == null ? new byte[0] : route.body();
    if (route != null && !route.lastModified().isEmpty()) {
      exchange.getResponseHeaders().add("Last-Modified", route.lastModified());
    }
    exchange.sendResponseHeaders(
        route == null ? NOT_FOUND : OK,
        body.length == 0 ? -1 : body.length
    );
    if (body.length > 0) {
      exchange.getResponseBody().write(body);
    }
    exchange.close();
  }
}
