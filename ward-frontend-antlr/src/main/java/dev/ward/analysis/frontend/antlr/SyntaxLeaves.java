package dev.ward.analysis.frontend.antlr;

import dev.ward.analysis.domain.ir.Span;
import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.List;
import java.util.Map;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.Vocabulary;

/** The leaf nodes that {@link SyntaxTreeMapper} makes of single tokens: terminals and comments. */
final class SyntaxLeaves {
  private SyntaxLeaves() {}

  /** Returns the comment node of a hidden token. */
  static SyntaxNode comment(final Token token) {
    return new SyntaxNode(
        SyntaxTreeMapper.COMMENT_KIND,
        SyntaxSpans.comment(token),
        Map.of("text", token.getText()),
        List.of()
    );
  }

  /** Returns the terminal node of a token, of the kind its display name gives. */
  static SyntaxNode terminal(final Vocabulary vocabulary, final Token token) {
    return terminal(displayName(vocabulary, token.getType()), token);
  }

  /** Returns the terminal node of a token, of the given kind. */
  static SyntaxNode terminal(final String kind, final Token token) {
    final Span span = SyntaxSpans.token(token);
    return new SyntaxNode(kind, span, Map.of("text", token.getText()), List.of());
  }

  private static String displayName(final Vocabulary vocabulary, final int type) {
    final String name = vocabulary.getDisplayName(type);
    return name == null || name.isEmpty() ? "token" : name;
  }
}
