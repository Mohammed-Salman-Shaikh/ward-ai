package dev.ward.analysis.frontend.antlr;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.frontend.antlr.flow.FlowStripper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** Stripping Flow type syntax keeps the position of every character that stays. */
class FlowStrippingTest {
  @Test
  void strippingKeepsEveryOffsetLineAndColumn() throws IOException {
    for (final Path fixture : FlowSyntaxFixturesTest.fixtures()) {
      // A component declaration becomes a function declaration of the same length.
      final String text =
          Files.readString(fixture, StandardCharsets.UTF_8)
              .replaceAll("\\bcomponent (?=[A-Z])", "function  ");
      final String stripped = FlowStripper.strip(text);
      assertThat(stripped).as("length of %s", fixture).hasSameSizeAs(text);
      for (int i = 0; i < text.length(); i++) {
        final char kept = stripped.charAt(i);
        assertThat(kept == text.charAt(i) || kept == ' ' && text.charAt(i) != '\n')
            .as("%s offset %d", fixture, i)
            .isTrue();
      }
    }
  }

  @Test
  void valuesKeepTheirPositionAfterStrippedAnnotations() {
    final String stripped = FlowStripper.strip("// @flow\nconst answer: ?number = compute(1);\n");
    assertThat(stripped.indexOf("compute")).isEqualTo(
        "// @flow\nconst answer: ?number = compute(1);\n".indexOf("compute")
    );
    assertThat(stripped).doesNotContain("number");
  }
}
