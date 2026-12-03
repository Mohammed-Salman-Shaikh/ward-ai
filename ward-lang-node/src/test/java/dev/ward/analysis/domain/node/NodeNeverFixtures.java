package dev.ward.analysis.domain.node;

import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.frontend.antlr.AntlrLanguageFrontend;
import java.util.Optional;
import java.util.Set;

/** Parses a TypeScript file and asks {@link NodeNeverCalls} about its first expression statement. */
final class NodeNeverFixtures {
  static final String CALL_STOP = "stop(\"x\");\n";
  private static final String PATH = "src/a.ts";
  private static final String EXPRESSION_STATEMENT = "expressionStatement";

  private NodeNeverFixtures() {}

  static SyntaxNode parse(final String source) {
    final SourceUnit unit = new SourceUnit(PATH, AnalysisLanguage.TYPESCRIPT, source);
    return new AntlrLanguageFrontend().parse(unit).tree();
  }

  static boolean isNever(final String source, final Set<String> project) {
    final SyntaxNode tree = parse(source);
    return NodeNeverCalls.of(tree, project)
        .isNeverCall(statement(tree).orElseThrow(), NodeImports.of(tree, PATH));
  }

  private static Optional<SyntaxNode> statement(final SyntaxNode node) {
    if (EXPRESSION_STATEMENT.equals(node.kind())) {
      return Optional.of(node);
    }
    return node.children().stream()
        .map(NodeNeverFixtures::statement)
        .flatMap(Optional::stream)
        .findFirst();
  }
}
