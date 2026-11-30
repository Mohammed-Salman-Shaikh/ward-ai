package dev.ward.analysis.frontend.antlr.rust;

import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.TokenStream;
import org.antlr.v4.runtime.atn.ParserATNSimulator;

/** Asks {@link RustQuickPrediction} first, and the simulator of the generated parser otherwise. */
final class RustQuickSimulator extends ParserATNSimulator {
  /** The decisions of the one Rust grammar, read once; the prediction keeps no state. */
  private static final RustQuickPrediction QUICK = new RustQuickPrediction(RustParser._ATN);

  private final ParserATNSimulator adaptive;

  /**
   * Wraps the simulator of a parser.
   *
   * @param parser the parser
   * @param adaptive the simulator the generated parser created
   */
  RustQuickSimulator(final RustParserBase parser, final ParserATNSimulator adaptive) {
    super(parser, adaptive.atn, adaptive.decisionToDFA, adaptive.getSharedContextCache());
    this.adaptive = adaptive;
  }

  /** Returns the simulator this one wraps. */
  ParserATNSimulator adaptive() {
    return adaptive;
  }

  @Override
  public int adaptivePredict(
      final TokenStream input,
      final int decision,
      final ParserRuleContext outerContext
  ) {
    final int alternative = QUICK.predict(decision, input);
    return alternative == RustDecisions.UNDECIDED
        ? adaptive.adaptivePredict(input, decision, outerContext)
        : alternative;
  }
}
