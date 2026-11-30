package dev.ward.infrastructure.trust;

import static dev.ward.infrastructure.trust.RegistryServer.LEFT_PAD;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.ward.domain.trust.RegistryUnavailableException;
import dev.ward.infrastructure.json.ForyJsonCodec;
import dev.ward.infrastructure.trust.node.NpmRegistry;
import java.io.IOException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A registry that cannot answer is unavailable, and the error names no package. */
class HttpPackageRegistryFailureTest {
  private static final int ERROR = 503;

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
  void anotherStatusIsUnavailableNotAbsent() {
    server.answerUnknownWith(ERROR);
    assertThatThrownBy(() -> server.npm().exists("nope"))
        .isInstanceOf(RegistryUnavailableException.class)
        .hasMessageNotContaining("nope");
  }

  @Test
  void aServerThatIsGoneIsUnavailable() {
    final NpmRegistry registry = server.npm();
    server.stop();
    assertThatThrownBy(() -> registry.exists(LEFT_PAD))
        .isInstanceOf(RegistryUnavailableException.class)
        .hasMessageNotContaining(LEFT_PAD);
  }

  @Test
  void metadataIsOnlyReadOverHttps() {
    final NpmRegistry registry =
        new NpmRegistry("http://example.com", new RegistryHttp("test"), new ForyJsonCodec());
    assertThatThrownBy(() -> registry.exists(LEFT_PAD))
        .isInstanceOf(RegistryUnavailableException.class);
  }
}
