package dev.ward.analysis.frontend.antlr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.frontend.antlr.swift.SwiftLexer;
import dev.ward.analysis.frontend.antlr.swift.SwiftParser;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.atn.ParserATNSimulator;
import org.junit.jupiter.api.Test;

class SharedPredictionTest {
  private static final int SMALL_BUDGET = 50;
  private static final int UNITS = 12;
  private static final int THREADS = 4;
  private static final int ROUNDS = 3;

  @Test
  void clearsTheCacheOverTheBudgetAndKeepsTheTrees() {
    final List<String> units = units();
    final List<String> expected = trees(units, new SharedPrediction(Integer.MAX_VALUE));
    final SharedPrediction bounded = new SharedPrediction(SMALL_BUDGET);

    final List<String> actual = trees(units, bounded);

    assertTrue(bounded.clears() > 0, "the cache was never cleared");
    assertEquals(expected, actual, "a cleared cache changed a tree");
  }

  @Test
  void concurrentParsesWithClearingGiveTheSameTrees() throws Exception {
    final List<String> units = units();
    final List<String> expected = trees(units, new SharedPrediction(Integer.MAX_VALUE));
    final SharedPrediction bounded = new SharedPrediction(SMALL_BUDGET);
    final ExecutorService pool = Executors.newFixedThreadPool(THREADS);
    try {
      final List<Future<List<String>>> runs =
          IntStream.range(0, THREADS * ROUNDS)
              .mapToObj(run -> pool.submit(() -> trees(units, bounded)))
              .toList();
      for (final Future<List<String>> run : runs) {
        assertEquals(expected, run.get(), "a concurrent clear changed a tree");
      }
    } finally {
      pool.shutdownNow();
    }
    assertTrue(bounded.clears() > 0, "the cache was never cleared");
  }

  @Test
  void prepareGivesTheParserTheSharedCacheOnce() {
    final SwiftParser parser = parser("let a = 1\n");
    final ParserATNSimulator generated = parser.getInterpreter();

    SharedPrediction.prepare(parser);
    final ParserATNSimulator bound = parser.getInterpreter();
    SharedPrediction.prepare(parser);

    assertNotSame(
        generated.getSharedContextCache(),
        bound.getSharedContextCache(),
        "the parser kept the generated context cache"
    );
    assertSame(
        bound.getSharedContextCache(),
        parser.getInterpreter().getSharedContextCache(),
        "a second prepare replaced the simulator"
    );
    assertSame(generated.decisionToDFA, bound.decisionToDFA, "the DFA is not the shared one");
  }

  @Test
  void frontendParsesLeaveTheGeneratedContextCacheAlone() {
    final int before = GeneratedCache.size();

    new AntlrLanguageFrontend()
        .parse(new SourceUnit("Shape.swift", AnalysisLanguage.SWIFT, unit(UNITS)));

    assertEquals(before, GeneratedCache.size(), "the frontend filled the generated context cache");
  }

  private static List<String> trees(final List<String> units, final SharedPrediction prediction) {
    return units.stream().map(unit -> tree(unit, prediction)).toList();
  }

  private static String tree(final String unit, final SharedPrediction prediction) {
    final SwiftParser parser = parser(unit);
    prediction.bind(parser);
    return parser.top_level().toStringTree(parser);
  }

  private static SwiftParser parser(final String source) {
    final SwiftParser parser =
        new SwiftParser(new CommonTokenStream(new SwiftLexer(CharStreams.fromString(source))));
    parser.removeErrorListeners();
    return parser;
  }

  /** Units that differ in shape, so each one adds DFA states. */
  private static List<String> units() {
    return IntStream.range(0, UNITS).mapToObj(SharedPredictionTest::unit).toList();
  }

  private static String unit(final int index) {
    final StringBuilder source = new StringBuilder("enum Generated").append(index).append(" {\n");
    for (int member = 0; member <= index; member++) {
      source
          .append("  static func f")
          .append(member)
          .append("(_ x: Int, y: [String: Int?]) -> Int {\n")
          .append("    let total = x * ")
          .append(member)
          .append(" + (y[\"k\"] ?? 0 ?? 1)\n")
          .append("    guard total > 0 else { return x.map { $0 + 1 } ?? 0 }\n")
          .append("    return [1, 2, 3].reduce(total) { $0 &+ $1 } as? Int ?? total\n")
          .append("  }\n");
    }
    return source.append("}\n").toString();
  }

  /** Reads the context cache that the generated Swift parser keeps for its own simulators. */
  private static final class GeneratedCache extends SwiftParser {
    private GeneratedCache() {
      super(null);
    }

    static int size() {
      return _sharedContextCache.size();
    }
  }
}
