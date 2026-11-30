package dev.ward.infrastructure.trust;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.domain.trust.PackageRegistry;
import dev.ward.infrastructure.json.ForyJsonCodec;
import dev.ward.infrastructure.trust.cargo.CratesRegistry;
import dev.ward.infrastructure.trust.dotnet.NugetRegistry;
import dev.ward.infrastructure.trust.maven.MavenCentralRegistry;
import dev.ward.infrastructure.trust.swift.SwiftUrlRegistry;
import java.io.IOException;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The Maven, crates.io, NuGet and Swift adapters against a loopback server: no network. */
class EcosystemRegistriesTest {
  private static final String SWIFT_NAME = "github.com/apple/swift-nio";
  private static final String SWIFT_REPO = "/repos/apple/swift-nio";
  private static final String MAVEN_METADATA = "/maven2/org/acme/lib/maven-metadata.xml";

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

  private PackageRegistry maven() {
    return new MavenCentralRegistry(server.base() + "/maven2", http);
  }

  @Test
  void mavenKnowsAnArtifactByItsMetadataAndDatesAVersionByTheUploadOfItsPom() {
    server
        .on(MAVEN_METADATA, "<metadata/>")
        .onModified("/maven2/org/acme/lib/1.0/lib-1.0.pom", "Tue, 14 Nov 2023 22:13:20 GMT");
    final PackageRegistry registry = maven();
    assertThat(registry.exists("org.acme:lib")).isTrue();
    assertThat(registry.publishedAt("org.acme:lib", "1.0"))
        .contains(Instant.parse("2023-11-14T22:13:20Z"));
    assertThat(registry.exists("org.acme:nope")).isFalse();
  }

  @Test
  void mavenGivesNoDateForAVersionWithoutAPom() {
    assertThat(maven().publishedAt("org.acme:lib", "9.9")).isEmpty();
  }

  @Test
  void cratesDatesAVersionByItsCreationTimeWithAnOffset() {
    server.on(
        "/api/v1/crates/serde",
        "{\"versions\":[{\"num\":\"1.0.0\",\"created_at\":\"2024-05-01T09:00:00.123456+00:00\"}]}"
    );
    final PackageRegistry registry = new CratesRegistry(server.base(), http, codec);
    assertThat(registry.exists("serde")).isTrue();
    assertThat(registry.publishedAt("serde", "1.0.0"))
        .contains(Instant.parse("2024-05-01T09:00:00.123456Z"));
    assertThat(registry.publishedAt("serde", "2.0.0")).isEmpty();
    assertThat(registry.exists("no-such-crate")).isFalse();
  }

  @Test
  void nugetKnowsAnIdByTheFlatContainerAndDatesAVersionByItsGzippedRegistrationLeaf() {
    server
        .on("/flat/newtonsoft.json/index.json", "{\"versions\":[\"13.0.3\"]}")
        .onGzip(
            "/reg/newtonsoft.json/13.0.3.json",
            "{\"published\":\"2023-03-08T22:36:27.69+00:00\"}"
        );
    final PackageRegistry registry =
        new NugetRegistry(server.base() + "/flat", server.base() + "/reg", http, codec);
    assertThat(registry.exists("Newtonsoft.Json")).isTrue();
    assertThat(registry.publishedAt("Newtonsoft.Json", "13.0.3+build5"))
        .contains(Instant.parse("2023-03-08T22:36:27.690Z"));
    assertThat(registry.publishedAt("Newtonsoft.Json", "1.0.0")).isEmpty();
    assertThat(registry.exists("No.Such.Id")).isFalse();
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
