package dev.ward.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.ward.domain.config.WardConfiguration;
import dev.ward.domain.config.WardException;
import org.junit.jupiter.api.Test;
import org.tomlj.Toml;

class TomlMaxFindingsTest {
  private static final int SEVEN = 7;

  private static WardConfiguration parse(final String body) {
    return new TomlConfigurationReader().parse(Toml.parse("version = 2\n" + body));
  }

  @Test
  void defaultsToFifty() {
    assertThat(parse("").maxFindings()).isEqualTo(WardConfiguration.DEFAULT_MAX_FINDINGS);
  }

  @Test
  void readsTheTopLevelKey() {
    assertThat(parse("max-findings = 0\n").maxFindings()).isZero();
    assertThat(parse("max-findings = 7\n").maxFindings()).isEqualTo(SEVEN);
  }

  @Test
  void rejectsNegativeAndNonIntegerValues() {
    assertThatThrownBy(() -> parse("max-findings = -1\n"))
        .isInstanceOf(WardException.class)
        .hasMessageContaining("max-findings");
    assertThatThrownBy(() -> parse("max-findings = \"all\"\n"))
        .isInstanceOf(WardException.class)
        .hasMessageContaining("max-findings");
  }

  @Test
  void otherUnknownKeysAreStillRejected() {
    assertThatThrownBy(() -> parse("max-finding = 3\n"))
        .isInstanceOf(WardException.class)
        .hasMessageContaining("Unknown top-level key");
  }
}
