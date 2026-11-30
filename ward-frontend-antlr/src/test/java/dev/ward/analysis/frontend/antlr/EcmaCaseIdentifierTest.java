package dev.ward.analysis.frontend.antlr;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.port.ParseResult;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** A {@code case} followed by an identifier is a case clause, never a label. */
class EcmaCaseIdentifierTest {
  private static final Path TYPESCRIPT = Path.of("src/test/resources/syntax/typescript");
  private static final Path JAVASCRIPT = Path.of("src/test/resources/syntax/javascript");

  @ParameterizedTest(name = "case identifier {0}")
  @MethodSource("caseIdentifierFixtures")
  void caseIdentifierIsNeverALabel(final AnalysisLanguage language, final Path fixture)
      throws IOException {
    final ParseResult parsed =
        new AntlrLanguageFrontend()
            .parse(
                new SourceUnit(
                    "fixture",
                    language,
                    Files.readString(fixture, StandardCharsets.UTF_8)
                )
            );
    final List<String> kindsOfTree = new ArrayList<>();
    collectKinds(parsed.tree(), kindsOfTree);
    assertThat(kindsOfTree).filteredOn("labelledStatement"::equals).hasSize(1);
  }

  static Stream<Arguments> caseIdentifierFixtures() {
    return Stream.of(
        Arguments.of(AnalysisLanguage.TYPESCRIPT, TYPESCRIPT.resolve("switch-case-identifier.ts")),
        Arguments.of(AnalysisLanguage.JAVASCRIPT, JAVASCRIPT.resolve("switch-case-identifier.js"))
    );
  }

  private static void collectKinds(final SyntaxNode node, final List<String> kinds) {
    kinds.add(node.kind());
    node.children().forEach(child -> collectKinds(child, kinds));
  }
}
