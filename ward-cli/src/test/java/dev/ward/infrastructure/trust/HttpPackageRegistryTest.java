package dev.ward.infrastructure.trust;

import static dev.ward.infrastructure.trust.RegistryServer.LEFT_PAD;
import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.infrastructure.json.ForyJsonCodec;
import dev.ward.infrastructure.trust.node.NpmRegistry;
import dev.ward.infrastructure.trust.python.PypiRegistry;
import java.io.IOException;
import java.time.Instant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The npm and PyPI adapters against a loopback server: no network. */
class HttpPackageRegistryTest {
  private static final String VERSION = "1.3.0";

  private RegistryServer server;

  @BeforeEach
  void start() throws IOException {
    server = RegistryServer.start();
  }

  @AfterEach
  void stop() {
    server.stop();
  }

  @Test
  void npmKnowsAPackageAndDatesItsVersions() {
    final NpmRegistry registry = server.npm();
    assertThat(registry.exists(LEFT_PAD)).isTrue();
    assertThat(registry.publishedAt(LEFT_PAD, VERSION))
        .contains(Instant.parse("2018-04-09T10:00:00Z"));
    assertThat(registry.publishedAt(LEFT_PAD, "9.9.9")).isEmpty();
  }

  @Test
  void npmEncodesTheSlashOfAScopedName() {
    assertThat(server.npm().exists("@scope/pkg")).isTrue();
    assertThat(server.paths()).containsExactly("/@scope%2Fpkg");
  }

  @Test
  void aNameTheRegistryAnswers404ForDoesNotExist() {
    final NpmRegistry registry = server.npm();
    assertThat(registry.exists("nope")).isFalse();
    assertThat(registry.publishedAt("nope", "1.0.0")).isEmpty();
  }

  @Test
  void aNameIsAskedOnceAndThenKept() {
    final NpmRegistry registry = server.npm();
    registry.exists(LEFT_PAD);
    registry.publishedAt(LEFT_PAD, VERSION);
    registry.exists(LEFT_PAD);
    assertThat(server.paths()).containsExactly("/left-pad");
  }

  @Test
  void pypiDatesAVersionByItsFirstUploadedFile() {
    final PypiRegistry registry =
        new PypiRegistry(server.base(), new RegistryHttp("test"), new ForyJsonCodec());
    assertThat(registry.exists("pkg")).isTrue();
    assertThat(registry.publishedAt("pkg", "2.0")).contains(Instant.parse("2024-05-01T09:00:00Z"));
    assertThat(registry.publishedAt("pkg", "0.1")).isEmpty();
    assertThat(registry.exists("other")).isFalse();
  }
}
