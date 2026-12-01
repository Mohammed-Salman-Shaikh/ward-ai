package dev.ward.infrastructure.trust;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.infrastructure.json.ForyJsonCodec;
import dev.ward.infrastructure.trust.swift.SwiftUrlRegistry;
import java.io.IOException;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The Swift adapter against a loopback server: no network. */
class SwiftRegistryTest {
  private static final String SWIFT_NAME = "github.com/apple/swift-nio";
  private static final String SWIFT_REPO = "/repos/apple/swift-nio";

  private final RegistryHttp http = new RegistryHttp("test");
  private final ForyJsonCodec codec = new ForyJsonCodec();
  private StubServer server;

  @BeforeEach
  void start() throws IOException {
    server = StubServer.start();
  }

  @AfterEach
  void stop() {
    server.stop();
  }

  private SwiftUrlRegistry swift(final Optional<String> token) {
    return new SwiftUrlRegistry(server.base(), token, http, codec);
  }

  @Test
  void swiftDatesAVersionByTheCommitOfItsLightweightTagWithAVPrefix() {
    server
        .on(SWIFT_REPO, "{}")
        .on(
            SWIFT_REPO + "/git/ref/tags/v2.40.0",
            "{\"object\":{\"sha\":\"abc\",\"type\":\"commit\"}}"
        )
        .on(SWIFT_REPO + "/git/commits/abc", "{\"committer\":{\"date\":\"2024-05-01T09:00:00Z\"}}");
    final SwiftUrlRegistry registry = swift(Optional.empty());
    assertThat(registry.exists(SWIFT_NAME)).isTrue();
    assertThat(registry.publishedAt(SWIFT_NAME, "2.40.0"))
        .contains(Instant.parse("2024-05-01T09:00:00Z"));
    assertThat(registry.exists("github.com/apple/nope")).isFalse();
  }

  @Test
  void swiftDatesAVersionByTheTaggerOfItsAnnotatedTag() {
    server
        .on(SWIFT_REPO + "/git/ref/tags/2.40.0", "{\"object\":{\"sha\":\"def\",\"type\":\"tag\"}}")
        .on(SWIFT_REPO + "/git/tags/def", "{\"tagger\":{\"date\":\"2024-06-01T00:00:00Z\"}}");
    assertThat(swift(Optional.empty()).publishedAt(SWIFT_NAME, "2.40.0"))
        .contains(Instant.parse("2024-06-01T00:00:00Z"));
  }

  @Test
  void swiftGivesNoDateForAVersionWithoutATagAndReadsOnlyGithub() {
    final SwiftUrlRegistry registry = swift(Optional.empty());
    assertThat(registry.publishedAt(SWIFT_NAME, "9.9.9")).isEmpty();
    assertThat(registry.unsupported("gitlab.com/acme/lib")).isPresent();
    assertThat(registry.unsupported(SWIFT_NAME)).isEmpty();
  }

  @Test
  void swiftSendsItsTokenOnlyToItsOwnHostWhenOneIsGiven() {
    server.on(SWIFT_REPO, "{}");
    swift(Optional.of("tok")).exists(SWIFT_NAME);
    assertThat(server.authorizations()).containsExactly("Bearer tok");
  }
}
