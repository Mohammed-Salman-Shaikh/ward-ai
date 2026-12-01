package dev.ward.infrastructure.trust;

import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** The documents of a {@link StubServer}, and the record of the requests it received. */
final class StubRoutes {
  private static final int OK = 200;
  private static final int NOT_FOUND = 404;

  private final List<Route> routes = new CopyOnWriteArrayList<>();
  private final List<String> requests = new CopyOnWriteArrayList<>();
  private final List<String> authorizations = new CopyOnWriteArrayList<>();

  private record Route(String path, String fragment, byte[] body, String lastModified) {}

  void add(final String path, final String fragment, final byte[] body, final String modified) {
    routes.add(new Route(path, fragment, body.clone(), modified));
  }

  List<String> requests() {
    return List.copyOf(requests);
  }

  List<String> authorizations() {
    return List.copyOf(authorizations);
  }

  void answer(final HttpExchange exchange) throws IOException {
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
