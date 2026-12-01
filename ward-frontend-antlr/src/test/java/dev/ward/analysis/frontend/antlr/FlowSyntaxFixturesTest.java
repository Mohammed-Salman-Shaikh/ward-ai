package dev.ward.analysis.frontend.antlr;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.format.FormatOptions;
import dev.ward.analysis.domain.format.FormatResult;
import dev.ward.analysis.domain.format.FormatSafety;
import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.port.ParseResult;
import dev.ward.analysis.frontend.antlr.flow.FlowStripper;
import dev.ward.analysis.frontend.antlr.format.ecma.JavaScriptFormatSyntax;
import dev.ward.analysis.frontend.antlr.format.ecma.JavaScriptFormatter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** Flow-typed {@code .js} files marked {@code @flow} parse, with exact positions. */
class FlowSyntaxFixturesTest {
  private static final Path FLOW = Path.of("src/test/resources/syntax/flow");

  static List<Path> fixtures() throws IOException {
    try (Stream<Path> files = Files.list(FLOW)) {
      return files.sorted().toList();
    }
  }

  private static final Path UNMARKED = Path.of("src/test/resources/syntax/flow-unmarked");

  static List<Path> unmarkedFixtures() throws IOException {
    try (Stream<Path> files = Files.list(UNMARKED)) {
      return files.sorted().toList();
    }
  }

  private static ParseResult parse(final String text) {
    return new AntlrLanguageFrontend()
        .parse(new SourceUnit("fixture.js", AnalysisLanguage.JAVASCRIPT, text));
  }

  @ParameterizedTest(name = "flow {0}")
  @MethodSource("fixtures")
  void flowFixtureParsesWithoutDiagnostics(final Path fixture) throws IOException {
    final String text = Files.readString(fixture, StandardCharsets.UTF_8);
    assertThat(parse(text).diagnostics()).as("diagnostics of %s", fixture).isEmpty();
  }

  @ParameterizedTest(name = "unmarked flow {0}")
  @MethodSource("unmarkedFixtures")
  void flowWithoutThePragmaParses(final Path fixture) throws IOException {
    final String text = Files.readString(fixture, StandardCharsets.UTF_8);
    assertThat(parse(text).diagnostics()).as("diagnostics of %s", fixture).isEmpty();
  }

  @Test
  void theSameAnnotationsWithoutThePragmaParseToo() throws IOException {
    final String text =
        Files.readString(FLOW.resolve("annotations.js"), StandardCharsets.UTF_8)
            .replace("// @flow", "// plain");
    assertThat(parse(text).diagnostics()).isEmpty();
  }

  @Test
  void aFileThatIsNotFlowKeepsItsSyntaxError() {
    assertThat(parse("// @flow\nconst x = ;\n").diagnostics()).isNotEmpty();
    assertThat(parse("const x = ;\n").diagnostics()).isNotEmpty();
  }

  @Test
  void strippingKeepsEveryOffsetLineAndColumn() throws IOException {
    for (final Path fixture : fixtures()) {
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

  @Test
  void aSurrogatePairBeforeAnAnnotationDoesNotShiftTheOffsets() {
    final String source = "// @flow\nconst s = \"\uD83D\uDE00\"; const x: number = 1; run(x);\n";
    final String stripped = FlowStripper.strip(source);
    assertThat(stripped.indexOf("run(x)")).isEqualTo(source.indexOf("run(x)"));
    assertThat(stripped).doesNotContain("number");
    assertThat(parse(source).diagnostics()).isEmpty();
  }

  @Test
  void flowSyntaxThatIsNotSupportedStaysASyntaxError() {
    assertThat(parse("// @flow\nhook useThing(x: number) { return x; }\n").diagnostics())
        .isNotEmpty();
  }

  @Test
  void theFormatterRefusesFlowFilesInsteadOfRewritingThem() throws IOException {
    final String text = Files.readString(FLOW.resolve("annotations.js"), StandardCharsets.UTF_8);
    final JavaScriptFormatter formatter = new JavaScriptFormatter();
    final FormatResult result =
        new FormatSafety(new JavaScriptFormatSyntax())
            .formatSafely(formatter, FormatOptions.defaults(formatter.options()), text);
    assertThat(result).isInstanceOf(FormatResult.Refused.class);
  }
}
