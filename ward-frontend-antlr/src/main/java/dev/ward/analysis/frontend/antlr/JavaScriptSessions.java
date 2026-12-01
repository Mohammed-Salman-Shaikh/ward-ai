package dev.ward.analysis.frontend.antlr;

import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.port.LanguageFrontend;
import dev.ward.analysis.domain.port.ParseResult;
import dev.ward.analysis.frontend.antlr.flow.FlowStripper;
import dev.ward.analysis.frontend.antlr.javascript.JavaScriptLexer;
import dev.ward.analysis.frontend.antlr.javascript.JavaScriptParser;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;

/** The parser session of a JavaScript unit, which reads Flow type syntax when it has to. */
final class JavaScriptSessions {
  private JavaScriptSessions() {}

  /** JavaScript has no type assertion that JSX could clash with, so JSX is always recognized. */
  static LanguageFrontend session() {
    final JavaScriptLexer lexer = new JavaScriptLexer(CharStreams.fromString(""));
    final JavaScriptParser parser = new JavaScriptParser(new CommonTokenStream(lexer));
    lexer.setJsx(true);
    final LanguageFrontend session = new GrammarSession<>(lexer, parser, JavaScriptParser::program);
    return unit -> parseJavaScript(session, unit);
  }

  /**
   * A file marked {@code @flow} is parsed without its type syntax, which keeps every position. A
   * file without the pragma is parsed as written; only when that fails is it tried again without
   * type syntax, and the second tree is kept only if it has no syntax error.
   */
  private static ParseResult parseJavaScript(
      final LanguageFrontend session,
      final SourceUnit unit
  ) {
    final String stripped = FlowStripper.strip(unit.text());
    if (stripped != unit.text()) {
      return session.parse(withText(unit, stripped));
    }
    final ParseResult plain = session.parse(unit);
    if (plain.diagnostics().isEmpty()) {
      return plain;
    }
    final ParseResult flow = session.parse(withText(unit, FlowStripper.stripAlways(unit.text())));
    return flow.diagnostics().isEmpty() ? flow : plain;
  }

  private static SourceUnit withText(final SourceUnit unit, final String text) {
    return new SourceUnit(unit.path(), unit.language(), text);
  }
}
