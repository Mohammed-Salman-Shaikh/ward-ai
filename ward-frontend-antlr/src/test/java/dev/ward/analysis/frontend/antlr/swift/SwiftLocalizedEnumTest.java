package dev.ward.analysis.frontend.antlr.swift;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.Arrays;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.atn.ParseInfo;
import org.antlr.v4.runtime.atn.ProfilingATNSimulator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * A generated localisation file, one {@code enum} with many static functions that return a type,
 * parses in time that grows with its size (#934): the function result decision read to the end of
 * the file once for every function.
 */
class SwiftLocalizedEnumTest {
  private static final int ISSUE_MEMBERS = 200;

  private static final int MANY_MEMBERS = 1_800;

  /** The longest lookahead allowed; the adaptive prediction alone read to the end of the file. */
  private static final long SHORT_LOOKAHEAD = 40;

  /** The parse takes seconds even for 1,800 members; before #934 it took minutes. */
  private static final Duration PARSE_BUDGET = Duration.ofSeconds(60);

  @ParameterizedTest
  @ValueSource(ints = {ISSUE_MEMBERS, MANY_MEMBERS})
  void functionResultsAreDecidedWithinAFewTokens(final int members) {
    // Given
    final SwiftParser parser = parser(source(members));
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
    final ProfilingATNSimulator simulator =
        (ProfilingATNSimulator)((SwiftQuickSimulator)parser.getInterpreter()).adaptive();
    assertThat(
        Arrays.stream(new ParseInfo(simulator).getDecisionInfo())
            .mapToLong(decision -> Math.max(decision.SLL_MaxLook, decision.LL_MaxLook))
            .max()
            .orElseThrow()
    ).isLessThanOrEqualTo(SHORT_LOOKAHEAD);
  }

  @Test
  void quickPredictionKnowsTheFunctionResultDecisions() {
    assertThat(new SwiftQuickPrediction(parser("").getATN()).complete()).isTrue();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
          "func a() -> Int { 1 }\nfunc b() throws -> [String: Int] { [:] }\nfunc c() {}",
          "func d(x: Int) async -> (Int) -> Void { { _ in } }\nfunc e() - > Int { 1 }",
          "let f = { (x: Int) -> Int in x }\nlet g = { (x: Int) in x }\nlet h = a - b > c",
          "protocol P { func i() -> Int\nfunc j()\nsubscript(k: Int) -> Int { get } }",
      }
  )
  void sourceHasTheTreeOfTheAdaptivePrediction(final String source) {
    final SwiftParser quick = parser(source);
    final SwiftParser adaptive = adaptiveParser(source);

    assertThat(quick.top_level().toStringTree(quick) + quick.getNumberOfSyntaxErrors())
        .isEqualTo(
            adaptive.top_level().toStringTree(adaptive) + adaptive.getNumberOfSyntaxErrors()
        );
  }

  /** The file of #934: a documented static function per message. */
  private static String source(final int members) {
    final StringBuilder source = new StringBuilder("public enum Strings {\n");
    for (int index = 0; index < members; index++) {
      source
          .append("  /**\n   \"Message ")
          .append(index)
          .append("\"\n\n   - **en**: \"Message ")
          .append(index)
          .append("\"\n  */\n  public static func message_")
          .append(index)
          .append("() -> String {\n    return localizedString(\n      key: \"message_")
          .append(index)
          .append("\",\n      defaultValue: \"Message ")
          .append(index)
          .append("\",\n      count: nil,\n      substitutions: [:]\n    )\n  }\n");
    }
    return source.append("}\n").toString();
  }

  private static SwiftParser parser(final String source) {
    final SwiftLexer lexer = new SwiftLexer(CharStreams.fromString(source));
    lexer.removeErrorListeners();
    final SwiftParser parser = new SwiftParser(new CommonTokenStream(lexer));
    parser.removeErrorListeners();
    return parser;
  }

  private static SwiftParser adaptiveParser(final String source) {
    final SwiftLexer lexer = new SwiftLexer(CharStreams.fromString(source));
    lexer.removeErrorListeners();
    final SwiftParser parser =
        new SwiftParser(new CommonTokenStream(lexer)) {
          @Override
          public org.antlr.v4.runtime.atn.ParserATNSimulator getInterpreter() {
            return _interp;
          }
        };
    parser.removeErrorListeners();
    return parser;
  }
}
