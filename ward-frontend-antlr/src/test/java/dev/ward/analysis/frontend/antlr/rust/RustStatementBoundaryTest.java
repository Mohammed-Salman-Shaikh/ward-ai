package dev.ward.analysis.frontend.antlr.rust;

import static dev.ward.analysis.frontend.antlr.rust.RustQuickPredictionTest.parser;
import static org.assertj.core.api.Assertions.assertThat;

import org.antlr.v4.runtime.tree.ParseTree;
import org.antlr.v4.runtime.tree.xpath.XPath;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Where the quick prediction ends a statement and continues an expression, as rustc does. */
class RustStatementBoundaryTest {
  @ParameterizedTest
  @ValueSource(
      strings = {
          "fn a() { if c { } *x = 1; }",
          "fn b() { match m { _ => {} } (p, q) = r; }",
          "fn c() { loop { break } -1; }",
          "fn d() { { e } &f; }",
          "fn e() { if g { } else if h { } else { } *i += 1; }",
      }
  )
  void blockLikeStatementEndsBeforeAnOperatorAsInRustc(final String source) {
    final RustParser parser = parser(source);
    final ParseTree tree = parser.crate();

    assertThat(parser.getNumberOfSyntaxErrors()).isZero();
    assertThat(XPath.findAll(tree, "//statement", parser)).hasSize(2);
  }

  @Test
  void blockLikeExpressionTakesADotOrAQuestionMarkAsInRustc() {
    final RustParser parser = parser("fn a() { match m { _ => n }.go(); if c { d } else { e }?; }");
    final ParseTree tree = parser.crate();

    assertThat(parser.getNumberOfSyntaxErrors()).isZero();
    assertThat(XPath.findAll(tree, "//statement", parser)).hasSize(2);
  }

  @Test
  void castFollowedByLessThanOpensGenericArgumentsAsInRustc() {
    final RustParser parser = parser("fn a() -> bool { b as usize < c }");

    parser.crate();

    assertThat(parser.getNumberOfSyntaxErrors()).isPositive();
  }
}
