package dev.ward.infrastructure.trust;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import dev.ward.domain.trust.RegistryUnavailableException;
import dev.ward.infrastructure.json.ForyJsonCodec;
import dev.ward.infrastructure.trust.node.NpmRegistry;
import dev.ward.infrastructure.trust.python.PypiRegistry;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The npm and PyPI adapters against a loopback server: no network. */
class HttpPackageRegistryTest {
  private static final int OK = 200;
  private static final int NOT_FOUND = 404;
  private static final int ERROR = 503;
  private static final String NPM_DOCUMENT =
      "{\"name\":\"left-pad\",\"time\":{\"created\":\"2014-03-14T00:00:00.000Z\","
          + "\"1.3.0\":\"2018-04-09T10:00:00.000Z\"}}";
  private static final String PYPI_DOCUMENT =
      "{\"releases\":{\"2.0\":[{\"upload_time_iso_8601\":\"2024-05-01T10:00:00.123456Z\"},"
          + "{\"upload_time_iso_8601\":\"2024-05-01T09:00:00.000000Z\"}],\"0.1\":[]}}";

  private HttpServer server;
  private String base;
  private final List<String> paths = new CopyOnWriteArrayList<>();
  private volatile int unknownStatus = NOT_FOUND;

  @BeforeEach
  void start() throws IOException {
    server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    server.createContext(
        "/",
        exchange -> {
          final String path = exchange.getRequestURI().getRawPath();
          paths.add(path);
          final String body =
              switch (path) {
                case "/left-pad" -> NPM_DOCUMENT;
                case "/@scope%2Fpkg" -> NPM_DOCUMENT;
                case "/pypi/pkg/json" -> PYPI_DOCUMENT;
                default -> "";
              };
          final int status = body.isEmpty() ? unknownStatus : OK;
          final byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
          exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
          if (bytes.length > 0) {
            exchange.getResponseBody().write(bytes);
          }
          exchange.close();
        }
    );
    server.start();
    base = "http://localhost:" + server.getAddress().getPort();
  }

  @AfterEach
  void stop() {
    server.stop(0);
  }

  private NpmRegistry npm() {
    return new NpmRegistry(base, new RegistryHttp("test"), new ForyJsonCodec());
  }

  @Test
  void npmKnowsAPackageAndDatesItsVersions() {
    final NpmRegistry registry = npm();
    assertThat(registry.exists("left-pad")).isTrue();
    assertThat(registry.publishedAt("left-pad", "1.3.0"))
        .contains(Instant.parse("2018-04-09T10:00:00Z"));
    assertThat(registry.publishedAt("left-pad", "9.9.9")).isEmpty();
  }

  @Test
  void npmEncodesTheSlashOfAScopedName() {
    assertThat(npm().exists("@scope/pkg")).isTrue();
    assertThat(paths).containsExactly("/@scope%2Fpkg");
  }

  @Test
  void aNameTheRegistryAnswers404ForDoesNotExist() {
    final NpmRegistry registry = npm();
    assertThat(registry.exists("nope")).isFalse();
    assertThat(registry.publishedAt("nope", "1.0.0")).isEmpty();
  }

  @Test
  void aNameIsAskedOnceAndThenKept() {
    final NpmRegistry registry = npm();
    registry.exists("left-pad");
    registry.publishedAt("left-pad", "1.3.0");
    registry.exists("left-pad");
    assertThat(paths).containsExactly("/left-pad");
  }

  @Test
  void pypiDatesAVersionByItsFirstUploadedFile() {
    final PypiRegistry registry =
        new PypiRegistry(base, new RegistryHttp("test"), new ForyJsonCodec());
    assertThat(registry.exists("pkg")).isTrue();
    assertThat(registry.publishedAt("pkg", "2.0")).contains(Instant.parse("2024-05-01T09:00:00Z"));
    assertThat(registry.publishedAt("pkg", "0.1")).isEmpty();
    assertThat(registry.exists("other")).isFalse();
  }

  @Test
  void anotherStatusIsUnavailableNotAbsent() {
    unknownStatus = ERROR;
    assertThatThrownBy(() -> npm().exists("nope"))
        .isInstanceOf(RegistryUnavailableException.class)
        .hasMessageNotContaining("nope");
  }

  @Test
  void aServerThatIsGoneIsUnavailable() {
    final NpmRegistry registry = npm();
    server.stop(0);
    assertThatThrownBy(() -> registry.exists("left-pad"))
        .isInstanceOf(RegistryUnavailableException.class)
        .hasMessageNotContaining("left-pad");
  }

  @Test
  void metadataIsOnlyReadOverHttps() {
    final NpmRegistry registry =
        new NpmRegistry("http://example.com", new RegistryHttp("test"), new ForyJsonCodec());
    assertThatThrownBy(() -> registry.exists("left-pad"))
        .isInstanceOf(RegistryUnavailableException.class);
  }
}
