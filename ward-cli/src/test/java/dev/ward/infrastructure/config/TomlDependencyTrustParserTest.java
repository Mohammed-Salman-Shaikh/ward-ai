package dev.ward.infrastructure.config;

import static dev.ward.infrastructure.config.TomlConfigurationFixtures.read;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.ward.domain.config.DependencyTrustOptions;
import dev.ward.domain.config.GateConfiguration;
import dev.ward.domain.config.WardException;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TomlDependencyTrustParserTest {
  private static final int AGE = 5;
  private static final String HEAD = "version = 2\n\n[checks.dependency-trust]\n";

  @TempDir Path dir;
  private final TomlConfigurationReader reader = new TomlConfigurationReader();

  private GateConfiguration check(final String body) throws IOException {
    return read(reader, dir, HEAD + body).checks().get("dependency-trust");
  }

  @Test
  void aCheckNamedDependencyTrustNeedsNeitherUsesNorACommandAndGetsTheDefaults()
      throws IOException {
    final GateConfiguration check = check("profiles = [\"pre-push\", \"ci\"]\n");
    assertThat(check.type()).isEqualTo("dependency-trust");
    assertThat(check.command()).isEmpty();
    assertThat(check.dependencyTrust()).isEqualTo(DependencyTrustOptions.defaults());
    assertThat(check.dependencyTrust().minimumAgeDays()).isEqualTo(2);
  }

  @Test
  void readsTheMinimumAgeAndTheInternalNames() throws IOException {
    final GateConfiguration check =
        check(
            "uses = \"dependency-trust\"\nminimum-age-days = "
                + AGE
                + "\ninternal = [\"@company/*\", \"corp-tools\"]\n"
        );
    assertThat(check.dependencyTrust())
        .isEqualTo(new DependencyTrustOptions(AGE, List.of("@company/*", "corp-tools")));
  }

  @Test
  void zeroDaysIsAllowed() throws IOException {
    assertThat(check("minimum-age-days = 0\n").dependencyTrust().minimumAgeDays()).isZero();
  }

  @Test
  void internalNamesMatchExactlyOrByPrefix() {
    final DependencyTrustOptions options =
        new DependencyTrustOptions(2, List.of("@company/*", "corp-tools"));
    assertThat(options.isInternal("@company/ui")).isTrue();
    assertThat(options.isInternal("corp-tools")).isTrue();
    assertThat(options.isInternal("corp-tools-extra")).isFalse();
    assertThat(options.isInternal("@other/ui")).isFalse();
  }

  @Test
  void rejectsANegativeAgeAndABadInternalList() {
    assertThatThrownBy(() -> check("minimum-age-days = -1\n"))
        .isInstanceOf(WardException.class)
        .hasMessageContaining("minimum-age-days");
    assertThatThrownBy(() -> check("internal = [\"\"]\n"))
        .isInstanceOf(WardException.class)
        .hasMessageContaining("internal");
    assertThatThrownBy(() -> check("internal = \"x\"\n"))
        .isInstanceOf(WardException.class)
        .hasMessageContaining("internal");
  }

  @Test
  void rejectsTheOptionsOnAnotherCheck() {
    assertThatThrownBy(
        () ->
            read(reader, dir, "version = 2\n\n[checks.vulnerabilities]\nminimum-age-days = 1\n")
    )
        .isInstanceOf(WardException.class)
        .hasMessageContaining("only supported for the dependency-trust check");
  }
}
