package dev.ward.application.trust;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Where a manifest of each ecosystem names a package. */
class DeclarationLineTest {
  private static final int POM_LINE = 3;

  @Test
  void aMavenCoordinateIsFoundByItsArtifactId() {
    final String pom = "<dependencies>\n<dependency>\n<artifactId>guava</artifactId>\n";
    assertThat(DeclarationLine.of(Optional.of(pom), "com.google.guava:guava")).contains(POM_LINE);
  }

  @Test
  void aSwiftPackageIsFoundByItsRepositoryNameInAGitUrl() {
    final String manifest = "dependencies: [\n  .package(url: \"https://github.com/apple/swift-nio.git\")\n";
    assertThat(DeclarationLine.of(Optional.of(manifest), "github.com/apple/swift-nio")).contains(2);
  }
}
