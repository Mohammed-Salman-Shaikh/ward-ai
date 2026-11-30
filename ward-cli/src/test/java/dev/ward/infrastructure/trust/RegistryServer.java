package dev.ward.infrastructure.trust;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import dev.ward.infrastructure.json.ForyJsonCodec;
import dev.ward.infrastructure.trust.node.NpmRegistry;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/** A loopback server that answers like the npm and PyPI registries and records the paths asked. */
final class RegistryServer {
  static final String LEFT_PAD = "left-pad";
  private static final int OK = 200;
  private static final int NOT_FOUND = 404;
  private static final String NPM_DOCUMENT =
      "{\"name\":\"left-pad\",\"time\":{\"created\":\"2014-03-14T00:00:00.000Z\","
          + "\"1.3.0\":\"2018-04-09T10:00:00.000Z\"}}";
  private static final String PYPI_DOCUMENT =
      "{\"releases\":{\"2.0\":[{\"upload_time_iso_8601\":\"2024-05-01T10:00:00.123456Z\"},"
          + "{\"upload_time_iso_8601\":\"2024-05-01T09:00:00.000000Z\"}],\"0.1\":[]}}";

  private final HttpServer server;
  private final List<String> paths = new CopyOnWriteArrayList<>();
  private final AtomicInteger unknownStatus = new AtomicInteger(NOT_FOUND);

  private RegistryServer(final HttpServer server) {
    this.server = server;
  }

  /** Starts a server on a free loopback port. */
  static RegistryServer start() throws IOException {
    final RegistryServer registry =
        new RegistryServer(
            HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        );
    registry.server.createContext("/", registry::answer);
    registry.server.start();
    return registry;
  }

  void stop() {
    server.stop(0);
  }

  String base() {
    return "http://localhost:" + server.getAddress().getPort();
  }

  List<String> paths() {
    return List.copyOf(paths);
  }

  /** Answers {@code status} for every name the server does not hold. */
  void answerUnknownWith(final int status) {
    unknownStatus.set(status);
  }

  NpmRegistry npm() {
    return new NpmRegistry(base(), new RegistryHttp("test"), new ForyJsonCodec());
  }

  private void answer(final HttpExchange exchange) throws IOException {
    final String path = exchange.getRequestURI().getRawPath();
    paths.add(path);
    final String body =
        switch (path) {
          case "/left-pad", "/@scope%2Fpkg" -> NPM_DOCUMENT;
          case "/pypi/pkg/json" -> PYPI_DOCUMENT;
          default -> "";
        };
    final int status = body.isEmpty() ? unknownStatus.get() : OK;
    final byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
    if (bytes.length > 0) {
      exchange.getResponseBody().write(bytes);
    }
    exchange.close();
  }
}
