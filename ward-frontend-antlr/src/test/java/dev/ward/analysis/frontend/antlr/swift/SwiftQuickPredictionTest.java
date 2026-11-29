package dev.ward.analysis.frontend.antlr.swift;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.atn.ParseInfo;
import org.antlr.v4.runtime.atn.ParserATNSimulator;
import org.antlr.v4.runtime.atn.ProfilingATNSimulator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The quick prediction gives the tree of the adaptive prediction, and keeps the lookahead of a long
 * test class short (#880).
 */
class SwiftQuickPredictionTest {
  private static final List<Path> FIXTURES =
      List.of(Path.of("src/test/resources/syntax/swift"), Path.of("src/test/resources/fixtures"));

  /** The test class of #880 has about 35 observers; eight times as many must cost no more. */
  private static final int ISSUE_OBSERVERS = 35;

  private static final int MANY_OBSERVERS = 280;

  /** The generated test class has about this many lines, like the file of #880. */
  private static final int TEST_CLASS_LINES = 500;

  /** The longest lookahead allowed; the adaptive prediction alone read to the end of the class. */
  private static final long SHORT_LOOKAHEAD = 40;

  /** The parse of the generated class takes milliseconds; before #880 it grew with the class. */
  private static final Duration PARSE_BUDGET = Duration.ofSeconds(5);

  static List<Path> fixtures() throws IOException {
    final List<Path> files = new ArrayList<>();
    for (final Path folder : FIXTURES) {
      try (Stream<Path> children = Files.list(folder)) {
        children.filter(child -> child.toString().endsWith(".swift")).sorted().forEach(files::add);
      }
    }
    return files;
  }

  @Test
  void everyAnsweredDecisionIsFoundInTheGrammar() {
    assertThat(new SwiftQuickPrediction(parser("").getATN()).complete()).isTrue();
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
          "let a = TestObserver<Bool, Never>()\nlet b = Signal<(Int) -> Void, Never>.pipe()",
          "let c = a < b && c > (d)\nlet e = f<g, h>(i)\nlet j = k < l",
          "let m = Dictionary<String, Set<Int>>()\nlet n: Array<Int> = Array<Int>.init()",
          "let o = p <q, r> (s)\nlet t = u<v>\nfoo(w<x, y>(z))",
          "final class A {}\nopen class B {}\nlazy var c = 1\nfinal\nfoo()",
          "if a < b { c() } else if d { e() }\nswitch f { case 1: g()\ndefault: break }",
          "let h = if a { 1 } else { 2 }\nlet i = switch b { case 1: 2\ndefault: 3 }",
          "foo(1)\n(bar)\nbaz [1]\nqux\n[2].count\nlet v = w (x)",
          "let p = .defaults |> Params.lens.flag .~ true\nself.vm.outputs.a.observe(self.a.x)",
      }
  )
  void sourceHasTheTreeOfTheAdaptivePrediction(final String source) {
    assertThat(tree(parser(source))).isEqualTo(tree(adaptiveParser(source)));
  }

  @ParameterizedTest
  @ValueSource(ints = {ISSUE_OBSERVERS, MANY_OBSERVERS})
  void testClassOfTheIssueIsDecidedWithinAFewTokens(final int observers) {
    // Given
    final String source = testClass(observers, "");
    final SwiftParser parser = parser(source);
    parser.setProfile(true);

    // When
    assertTimeoutPreemptively(
        PARSE_BUDGET,
        () -> {
          parser.top_level();
        }
    );

    // Then
    assertThat(parser.getNumberOfSyntaxErrors()).isZero();
    assertThat(longestLookahead(parser)).isLessThanOrEqualTo(SHORT_LOOKAHEAD);
  }

  @Test
  void unparsableTestClassReportsItsErrorsWithinAFewTokens() {
    // Given
    final String source = testClass(ISSUE_OBSERVERS, "    let broken = ) ( ]");
    final SwiftParser parser = parser(source);
    parser.setProfile(true);

    // When
    assertTimeoutPreemptively(
        PARSE_BUDGET,
        () -> {
          parser.top_level();
        }
    );

    // Then
    assertThat(parser.getNumberOfSyntaxErrors()).isPositive();
    assertThat(longestLookahead(parser)).isLessThanOrEqualTo(SHORT_LOOKAHEAD);
  }

  /**
   * A test class of the shape of #880: observer properties with generic arguments, a {@code setUp}
   * that observes each of them, and tests that build their parameters with lens operators.
   */
  private static String testClass(final int observers, final String extraLine) {
    final List<String> lines = new ArrayList<>();
    lines.add("import XCTest");
    lines.add("");
    lines.add("final class ViewModelTests: TestCase {");
    lines.add("  private let vm: ViewModelType = ViewModel()");
    for (int index = 0; index < observers; index++) {
      lines.add(observer(index));
    }
    lines.add("");
    lines.add("  override func setUp() {");
    lines.add("    super.setUp()");
    for (int index = 0; index < observers; index++) {
      lines.add("    self.vm.outputs.out" + index + ".observe(self.out" + index + ".observer)");
    }
    lines.add("  }");
    for (int test = 0; lines.size() < TEST_CLASS_LINES; test++) {
      lines.addAll(testMethod(test, observers, extraLine));
    }
    lines.add("}");
    return String.join("\n", lines) + "\n";
  }

  private static String observer(final int index) {
    final String type = index % 2 == 0 ? "Bool" : "[String]";
    return "  private let out" + index + " = TestObserver<" + type + ", Never>()";
  }

  private static List<String> testMethod(final int test, final int observers, final String extra) {
    final List<String> lines = new ArrayList<>();
    lines.add("");
    lines.add("  func testCase" + test + "() {");
    lines.add("    let params = .defaults |> Params.lens.flag" + test + " .~ true");
    if (!extra.isEmpty()) {
      lines.add(extra);
    }
    lines.add("    self.vm.inputs.configureWith(params: params)");
    lines.add("    self.vm.inputs.viewDidLoad()");
    lines.add("    self.out" + test % observers + ".assertValues([true])");
    lines.add("  }");
    return lines;
  }

  private static long longestLookahead(final SwiftParser parser) {
    final ParserATNSimulator simulator = ((SwiftQuickSimulator)parser.getInterpreter()).adaptive();
    return Arrays.stream(new ParseInfo((ProfilingATNSimulator)simulator).getDecisionInfo())
        .mapToLong(decision -> Math.max(decision.SLL_MaxLook, decision.LL_MaxLook))
        .max()
        .orElseThrow();
  }

  private static String tree(final SwiftParser parser) {
    final String tree = parser.top_level().toStringTree(parser);
    return parser.getNumberOfSyntaxErrors() + " " + tree;
  }

  private static SwiftParser parser(final String source) {
    final SwiftLexer lexer = new SwiftLexer(CharStreams.fromString(source));
    lexer.removeErrorListeners();
    final SwiftParser parser = new SwiftParser(new CommonTokenStream(lexer));
    parser.removeErrorListeners();
    return parser;
  }

  /** A parser whose every decision goes to the simulator of the generated parser. */
  private static SwiftParser adaptiveParser(final String source) {
    final SwiftLexer lexer = new SwiftLexer(CharStreams.fromString(source));
    lexer.removeErrorListeners();
    final SwiftParser parser =
        new SwiftParser(new CommonTokenStream(lexer)) {
          @Override
          public ParserATNSimulator getInterpreter() {
            return _interp;
          }
        };
    parser.removeErrorListeners();
    return parser;
  }
}
