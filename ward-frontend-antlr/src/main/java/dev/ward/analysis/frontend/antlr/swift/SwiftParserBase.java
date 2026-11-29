package dev.ward.analysis.frontend.antlr.swift;

import org.antlr.v4.runtime.Parser;
import org.antlr.v4.runtime.TokenStream;
import org.antlr.v4.runtime.atn.ParserATNSimulator;

/** The base of the generated Swift parser: it answers some decisions with a quick prediction. */
public abstract class SwiftParserBase extends Parser {
  private SwiftQuickSimulator quick;

  /**
   * Creates the parser over the given token stream.
   *
   * @param input the tokens to parse
   */
  public SwiftParserBase(final TokenStream input) {
    super(input);
  }

  /**
   * Returns the simulator of the generated parser behind the quick prediction of the decisions that
   * {@link SwiftQuickPrediction} names. A profiling run replaces the simulator, and is then wrapped
   * too.
   */
  @Override
  public ParserATNSimulator getInterpreter() {
    final ParserATNSimulator generated = super.getInterpreter();
    if (generated == null) {
      return null;
    }
    if (quick == null || quick.adaptive() != generated) {
      quick = new SwiftQuickSimulator(this, generated);
    }
    return quick;
  }
}
