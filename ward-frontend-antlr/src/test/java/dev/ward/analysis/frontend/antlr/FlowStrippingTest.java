package dev.ward.analysis.frontend.antlr;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.frontend.antlr.flow.FlowStripper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Stripping Flow type syntax keeps the position of every character that stays. */
class FlowStrippingTest {
  /** Fixtures whose match and enum syntax is rewritten into other characters of the same length. */
  private static final Set<String> REWRITTEN =
      Set.of("match-expressions.js", "match-statements.js", "enums.js");

  private static String lineBreaks(final String text) {
    return text.replaceAll("[^\n]", "");
  }

  @Test
  void strippingKeepsEveryOffsetLineAndColumn() throws IOException {
    for (final Path fixture : FlowSyntaxFixturesTest.fixtures()) {
      // A component declaration becomes a function declaration of the same length.
      final String text =
          Files.readString(fixture, StandardCharsets.UTF_8)
              .replaceAll("\\bcomponent (?=[A-Z])", "function  ");
      final String stripped = FlowStripper.strip(text);
      assertThat(stripped).as("length of %s", fixture).hasSameSizeAs(text);
      if (REWRITTEN.contains(fixture.getFileName().toString())) {
        assertThat(lineBreaks(stripped)).as("line breaks of %s", fixture).isEqualTo(
            lineBreaks(text)
        );
        continue;
      }
      for (int i = 0; i < text.length(); i++) {
        final char kept = stripped.charAt(i);
        // A cast operand gets parentheses in the blanks around it.
        final boolean parenthesis = (kept == '(' || kept == ')') && text.charAt(i) == ' ';
        assertThat(kept == text.charAt(i) || parenthesis || kept == ' ' && text.charAt(i) != '\n')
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

  @Test
  void matchAsAnOrdinaryNameIsLeftAlone() {
    final String plain =
        "const match = 1;\nconst found = match(input);\nitems.match(/b/);\nfoo(match);\n"
            + "function match2(match) { return match(1) }\n"
            + "class A { match(x) { return x; } }\n";
    assertThat(FlowStripper.stripAlways(plain)).isEqualTo(plain);
  }

  @Test
  void aMatchStatementBecomesAnIfOverLabelledBlocks() {
    final String source = "match (x) {\n  'a' => { f(); }\n  _ => {}\n}\n";
    assertThat(FlowStripper.stripAlways(source))
        .isEqualTo("if    (x) {\n  _   :  { f(); }\n  _ :  {}\n}\n");
  }

  @Test
  void aMatchExpressionBecomesAnArrayOfTheScrutineeAndTheValues() {
    final String source = "const v = match (x) { 1 => a(), _ => 0 };\n";
    assertThat(FlowStripper.stripAlways(source))
        .isEqualTo("const v = [     (x) ,      a(),      0 ];\n");
  }

  @Test
  void anEnumKeepsItsNameAsAVariable() {
    assertThat(FlowStripper.stripAlways("enum E of string { A = 'a' }\n"))
        .isEqualTo("var  E          ={         }\n");
  }

  @Test
  void anAsCastKeepsItsOperandInParenthesesLikeATypecast() {
    assertThat(FlowStripper.stripAlways("x = x as T;\n")).isEqualTo("x =(x)    ;\n");
    assertThat(FlowStripper.stripAlways("o.a = o.a as T;\n")).isEqualTo("o.a =(o.a)    ;\n");
    assertThat(FlowStripper.stripAlways("f(x as T);\n")).isEqualTo("f(x     );\n");
  }
}
