package dev.ward.infrastructure.rule.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The versions the parity test writes into its project are those of the pinned upstream lists. */
final class DotnetAnalyzerPinnedVersionsTest {
  private static final Path UPSTREAM = Path.of("src/test/resources/catalog/upstream");

  @Test
  @DisplayName("the parity test installs the analyzer versions of the pinned lists")
  void theParityTestVersionsEqualThePinnedListVersions() {
    assertThat(
        UPSTREAM.resolve(
            "dotnet-analyzers-" + DotnetAnalyzerParitySmokeTest.NET_ANALYZERS_VERSION + ".txt"
        )
    )
        .exists();
    assertThat(
        UPSTREAM.resolve(
            "dotnet-code-style-" + DotnetAnalyzerParitySmokeTest.CODE_STYLE_VERSION + ".txt"
        )
    )
        .exists();
    assertThat(
        UPSTREAM.resolve("stylecop-" + DotnetAnalyzerParitySmokeTest.STYLECOP_VERSION + ".txt")
    )
        .exists();
    assertThat(Files.isDirectory(UPSTREAM)).isTrue();
  }
}
