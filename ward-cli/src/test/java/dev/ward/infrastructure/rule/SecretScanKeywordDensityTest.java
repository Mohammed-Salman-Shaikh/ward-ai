package dev.ward.infrastructure.rule;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.rule.RuleMatch;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * The rules whose regex has a keyword behind a long word prefix must stay cheap on text that is
 * full of their keyword, such as a Java file about that vendor.
 */
final class SecretScanKeywordDensityTest extends SecretScanSupport {
  private static final int LINES = 4_000;
  private static final int ONE_LINE = 2_000;
  private static final int REPEATS = 3;

  @ParameterizedTest
  @CsvSource(
      {
          "cohere-api-token,Cohere",
          "cisco-meraki-api-key,Meraki",
          "okta-access-token,Okta",
          "privateai-api-token,PrivateAI",
          "sumologic-access-id,Sumo",
      }
  )
  void textFullOfTheKeywordIsScannedWithinTheWorkBudget(final String rule, final String keyword) {
    final String dotted = (keyword + ".").repeat(8) + "\n";
    final String oneLine = keyword.repeat(ONE_LINE) + "\n";

    for (final String text : List.of(dotted.repeat(LINES), oneLine)) {
      final List<RuleMatch> matches =
          Assertions.assertTimeout(Duration.ofSeconds(5), () -> run(bundled(rule), CONFIG, text));

      assertThat(matches).isEmpty();
    }
  }

  @Test
  void aCohereTokenAfterDenseKeywordsIsStillFound() {
    final String prefix = "CohereCohere.Cohere-".repeat(REPEATS);
    final String body = "aB3dE5gH7jK9mN1pQ3sT5vW7yZ9bD1fH3jL5xC2v";
    final String text = prefix + "_api_key = \"" + body + "\"\n";

    assertThat(run(bundled("cohere-api-token"), CONFIG, text)).hasSize(1);
  }
}
