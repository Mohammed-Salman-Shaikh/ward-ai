package dev.ward.analysis.domain.rule.check;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DepthCheckTest {
  private static final String IF = "if";
  private static final String METHOD = "method";
  private static final String CONDITION = "condition";
  private static final String KEYWORD = "keyword";

  private final TreeLayout gen = new TreeLayout();

  private static DepthCheck check(final int max) {
    return new DepthCheck(NodeFilter.of(Set.of(IF)), Set.of(METHOD), max, "depth {value} > {max}");
  }

  @Test
  void reportsANodeNestedDeeperThanTheLimit() {
    final SyntaxNode a = gen.leaf(CONDITION, "a");
    final SyntaxNode b = gen.leaf(CONDITION, "b");
    final SyntaxNode c = gen.leaf(CONDITION, "c");
    final SyntaxNode root = gen.node(METHOD, gen.node(IF, a, gen.node(IF, b, gen.node(IF, c))));

    assertThat(TreeLayout.messages(check(1).matches(root))).containsExactly("depth 2 > 1");
  }

  @Test
  void acceptsNestingWithinTheLimit() {
    final SyntaxNode a = gen.leaf(CONDITION, "a");
    final SyntaxNode b = gen.leaf(CONDITION, "b");
    final SyntaxNode root = gen.node(METHOD, gen.node(IF, a, gen.node(IF, b)));

    assertThat(check(1).matches(root)).isEmpty();
  }

  @Test
  void aResetKindStartsTheCountAgain() {
    final SyntaxNode a = gen.leaf(CONDITION, "a");
    final SyntaxNode b = gen.leaf(CONDITION, "b");
    final SyntaxNode c = gen.leaf(CONDITION, "c");
    final SyntaxNode root =
        gen.node("unit", gen.node(IF, a, gen.node(METHOD, gen.node(IF, b, gen.node(IF, c)))));

    assertThat(check(1).matches(root)).isEmpty();
  }

  @Test
  void anElseIfContinuesTheChainWithoutNesting() {
    final SyntaxNode a = gen.leaf(CONDITION, "a");
    final SyntaxNode otherwise = gen.leaf(KEYWORD, "else");
    final SyntaxNode b = gen.leaf(CONDITION, "b");
    final SyntaxNode root = gen.node(METHOD, gen.node(IF, a, otherwise, gen.node(IF, b)));

    assertThat(check(0).matches(root)).isEmpty();
  }

  @Test
  void anIfAfterAnotherTokenNests() {
    final SyntaxNode a = gen.leaf(CONDITION, "a");
    final SyntaxNode then = gen.leaf(KEYWORD, "then");
    final SyntaxNode b = gen.leaf(CONDITION, "b");
    final SyntaxNode root = gen.node(METHOD, gen.node(IF, a, then, gen.node(IF, b)));

    assertThat(TreeLayout.messages(check(0).matches(root))).containsExactly("depth 1 > 0");
  }
}
