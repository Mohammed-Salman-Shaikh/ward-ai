package dev.ward.analysis.frontend.antlr;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class RustMacroArgumentsTest {
  /** The column of {@code String::from} in the {@code vec!} line of the first test. */
  private static final int ARGUMENT_COLUMN = 18;

  private static SyntaxNode parse(final String source) {
    return new AntlrLanguageFrontend()
        .parse(new SourceUnit("m.rs", AnalysisLanguage.RUST, source))
        .tree();
  }

  private static List<SyntaxNode> all(final SyntaxNode node, final String kind) {
    final List<SyntaxNode> found = new ArrayList<>();
    if (kind.equals(node.kind())) {
      found.add(node);
    }
    node.children().forEach(child -> found.addAll(all(child, kind)));
    return found;
  }

  private static String leaves(final SyntaxNode node) {
    if (node.children().isEmpty()) {
      return node.fields().getOrDefault("text", "");
    }
    return node.children().stream().map(RustMacroArgumentsTest::leaves).reduce("", String::concat);
  }

  @Test
  void theArgumentsOfAStdMacroAreExpressionsAtTheirPositionInTheFile() {
    final SyntaxNode root = parse("fn f() {\n    let a = vec![String::from(\"\"), 1];\n}\n");

    final List<SyntaxNode> calls =
        all(root, "expression").stream()
            .filter(node -> leaves(node).equals("String::from(\"\")"))
            .toList();

    assertThat(calls).isNotEmpty();
    assertThat(calls.get(0).span().startLine()).isEqualTo(2);
    assertThat(calls.get(0).span().startColumn()).isEqualTo(ARGUMENT_COLUMN);
  }

  @Test
  void aStatementMacroAndANestedMacroAreExpressionsToo() {
    final SyntaxNode root = parse("fn f() {\n    println!(\"{}\", format!(\"{}\", g(1)));\n}\n");

    assertThat(all(root, "expression").stream().map(RustMacroArgumentsTest::leaves))
        .contains("g(1)");
  }

  @Test
  void aNamedFormatArgumentIsNotAnAssignment() {
    final SyntaxNode root = parse("fn f() {\n    println!(\"{div}\", div = div);\n}\n");

    assertThat(all(root, "macroNamedArgument")).hasSize(1);
    assertThat(all(root, "expression").stream().map(RustMacroArgumentsTest::leaves))
        .contains("div")
        .doesNotContain("div=div");
  }

  @Test
  void theTextOfTheCallAndItsCommentsAreKept() {
    final SyntaxNode root = parse("fn f() {\n    vec![1, /* two */ 2 /* end */];\n}\n");

    assertThat(leaves(root)).contains("vec![1,/* two */2/* end */]");
    assertThat(SyntaxTrees.comments(root)).hasSize(2);
  }

  @Test
  void aMacroOutsideTheListKeepsItsTokens() {
    final SyntaxNode root = parse("fn f() {\n    other!(String::from(\"\"));\n}\n");

    assertThat(all(root, "tokenTree")).isNotEmpty();
    assertThat(all(root, "expression").stream().map(RustMacroArgumentsTest::leaves))
        .doesNotContain("String::from(\"\")");
  }

  @Test
  void argumentsThatAreNotExpressionsKeepTheirTokens() {
    final SyntaxNode root = parse("fn f() {\n    println!(a => b);\n}\n");

    assertThat(all(root, "tokenTree")).isNotEmpty();
  }
}
