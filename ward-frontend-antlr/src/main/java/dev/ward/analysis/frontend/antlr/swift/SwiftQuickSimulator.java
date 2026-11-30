package dev.ward.analysis.frontend.antlr.swift;

import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.TokenStream;
import org.antlr.v4.runtime.atn.ParserATNSimulator;

/** Asks {@link SwiftQuickPrediction} first, and the simulator of the generated parser otherwise. */
final class SwiftQuickSimulator extends ParserATNSimulator {
  private final ParserATNSimulator adaptive;
  private final SwiftQuickPrediction quick;

  /**
   * Wraps the simulator of a parser.
   *
   * @param parser the parser
   * @param adaptive the simulator the generated parser created
   */
  SwiftQuickSimulator(final SwiftParserBase parser, final ParserATNSimulator adaptive) {
    super(parser, adaptive.atn, adaptive.decisionToDFA, adaptive.getSharedContextCache());
    this.adaptive = adaptive;
    this.quick = new SwiftQuickPrediction(adaptive.atn);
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
    final int alternative = quick.predict(decision, input);
    return alternative == SwiftQuickPrediction.UNDECIDED
        ? adaptive.adaptivePredict(input, decision, outerContext)
        : alternative;
  }
}
