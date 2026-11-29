package dev.ward.analysis.frontend.antlr.rust;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.atn.ParseInfo;
import org.antlr.v4.runtime.atn.ParserATNSimulator;
import org.antlr.v4.runtime.atn.ProfilingATNSimulator;
import org.antlr.v4.runtime.tree.ParseTree;
import org.antlr.v4.runtime.tree.xpath.XPath;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The quick prediction gives the tree of the adaptive prediction, and keeps the lookahead of a
 * module of nested functions short (#919).
 */
class RustQuickPredictionTest {
  private static final Path FIXTURES = Path.of("src/test/resources");

  /**
   * The longest lookahead allowed; the adaptive prediction alone read each statement to its end,
   * and a statement around nested blocks to the end of all of them.
   */
  private static final long SHORT_LOOKAHEAD = 40;

  /** The parse of the generated module takes milliseconds; before #919 it took seconds. */
  private static final Duration PARSE_BUDGET = Duration.ofSeconds(5);

  static List<Path> fixtures() throws IOException {
    try (Stream<Path> files = Files.walk(FIXTURES)) {
      return files.filter(file -> file.toString().endsWith(".rs")).sorted().toList();
    }
  }

  @Test
  void everyAnsweredDecisionIsFoundInTheGrammar() {
    assertThat(new RustQuickPrediction(parser("").getATN()).complete()).isTrue();
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("fixtures")
  void fixtureHasTheTreeOfTheAdaptivePrediction(final Path fixture) throws IOException {
    final String source = Files.readString(fixture, StandardCharsets.UTF_8);

    assertThat(tree(parser(source))).isEqualTo(tree(adaptiveParser(source)));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
          "fn a() { if let Point { x, y } = p { x } else { y } }",
          "fn b() { while let Some(Pair { left, .. }) = it.next() { left.go(); } }",
          "fn c() { for Point { x, y } in points { draw(x, y); } count }",
          "fn d() { show!(x); show! { y } show![z]; total }",
          "fn e() { match v { _ => 1 }.max(2); if c { 1 } else { 2 } - 3; }",
          "fn f() { if c {} *x = 1; loop { break } -1 }",
          "fn g() { let A | B = x; let C(d) = e else { return }; let f: u8; }",
          "fn h() { a.b(c).d.0.e::<u8>(f).await?; self.g = h(i)[j]; k += 1; l }",
          "fn i() -> Box<dyn Fn(u8) -> u8 + Send> { let m: Vec<Option<u8>> = n::<u8>(); o }",
          "fn j() { unsafe { p() } unsafe fn q() {} struct R; union S { t: u8 } }",
          "fn k() { let u = V { w, x: 1, ..y }; if z == V {} { } }",
          "fn l() { 'outer: loop { break 'outer; } async { a }.await; || { b } }",
      }
  )
  void sourceHasTheTreeOfTheAdaptivePrediction(final String source) {
    assertThat(tree(parser(source))).isEqualTo(tree(adaptiveParser(source)));
  }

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

  @Test
  void moduleOfNestedFunctionsIsDecidedWithinAFewTokens() {
    // Given
    final RustParser parser = parser(RustGeneratedModule.source());
    parser.setProfile(true);

    // When
    assertTimeoutPreemptively(
        PARSE_BUDGET,
        () -> {
          parser.crate();
        }
    );

    // Then
    assertThat(parser.getNumberOfSyntaxErrors()).isZero();
    assertThat(longestLookahead(parser)).isLessThanOrEqualTo(SHORT_LOOKAHEAD);
  }

  private static long longestLookahead(final RustParser parser) {
    final ParserATNSimulator simulator = ((RustQuickSimulator)parser.getInterpreter()).adaptive();
    return Arrays.stream(new ParseInfo((ProfilingATNSimulator)simulator).getDecisionInfo())
        .mapToLong(decision -> Math.max(decision.SLL_MaxLook, decision.LL_MaxLook))
        .max()
        .orElseThrow();
  }

  private static String tree(final RustParser parser) {
    final String tree = parser.crate().toStringTree(parser);
    return parser.getNumberOfSyntaxErrors() + " " + tree;
  }

  private static RustParser parser(final String source) {
    final RustLexer lexer = new RustLexer(CharStreams.fromString(source));
    lexer.removeErrorListeners();
    final RustParser parser = new RustParser(new CommonTokenStream(lexer));
    parser.removeErrorListeners();
    return parser;
  }

  /** A parser whose every decision goes to the simulator of the generated parser. */
  private static RustParser adaptiveParser(final String source) {
    final RustLexer lexer = new RustLexer(CharStreams.fromString(source));
    lexer.removeErrorListeners();
    final RustParser parser =
        new RustParser(new CommonTokenStream(lexer)) {
          @Override
          public ParserATNSimulator getInterpreter() {
            return _interp;
          }
        };
    parser.removeErrorListeners();
    return parser;
  }
}
