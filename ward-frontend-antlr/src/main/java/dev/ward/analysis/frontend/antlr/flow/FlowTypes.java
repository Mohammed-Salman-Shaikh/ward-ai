package dev.ward.analysis.frontend.antlr.flow;

import dev.ward.analysis.frontend.antlr.javascript.JavaScriptLexer;

/**
 * Finds where a Flow type ends. A type is never built: the stripper only needs the index of the
 * token after it, or -1 when the tokens are not a type.
 */
final class FlowTypes {
  private static final int NONE = -1;
  private static final int TYPE_ARGUMENT_STEP = 1;

  private final FlowTokens tokens;
  private final FlowTypePrimaries primaries;

  FlowTypes(final FlowTokens tokens) {
    this.tokens = tokens;
    this.primaries = new FlowTypePrimaries(tokens, this);
  }

  /**
   * Returns the index after the type that starts at {@code from}.
   *
   * @param from the index of the first token of the type
   * @param bare {@code true} when {@code A => B} must not be read as a function type, because the
   *     {@code =>} belongs to an arrow function whose return type this is
   * @return the index after the type, or -1
   */
  int type(final int from, final boolean bare) {
    final int checked = union(from, bare);
    return checked > 0 && tokens.is(checked, JavaScriptLexer.Extends)
        ? conditional(checked, bare)
        : checked;
  }

  /**
   * Returns the index after the return type that starts at {@code from}: a type, a type guard
   * {@code x is T} or {@code implies x is T}, and a {@code %checks} predicate.
   *
   * @param from the index of the first token of the return type
   * @param bare {@code true} when {@code A => B} must not be read as a function type
   * @return the index after the return type, or -1
   */
  int returnType(final int from, final boolean bare) {
    final boolean implies =
        tokens.isText(from, "implies") && tokens.word(from + 1) && tokens.isText(from + 2, "is");
    final int end = type(implies ? from + 1 : from, bare);
    final boolean guard =
        end > 0 && tokens.isText(end, "is") && tokens.word(end + 1) && tokens.sameLine(
            end - 1,
            end
        );
    return predicate(guard ? type(end + 1, bare) : end);
  }

  /** {@code A extends B ? C : D}; without the {@code ?} the {@code extends} is a bound, not ours. */
  private int conditional(final int extendsAt, final boolean bare) {
    final int bound = union(extendsAt + 1, bare);
    if (bound <= 0 || !tokens.is(bound, JavaScriptLexer.QuestionMark)) {
      return extendsAt;
    }
    final int whenTrue = type(bound + 1, false);
    return whenTrue > 0 && tokens.is(whenTrue, JavaScriptLexer.Colon)
        ? type(whenTrue + 1, bare)
        : extendsAt;
  }

  private int union(final int from, final boolean bare) {
    int next = tokens.is(from, JavaScriptLexer.BitOr) ? from + 1 : from;
    next = intersection(next, bare);
    while (next > 0 && tokens.is(next, JavaScriptLexer.BitOr)) {
      next = intersection(next + 1, bare);
    }
    return next;
  }

  /**
   * Returns the index after the list {@code <...>} that starts at {@code from}: type arguments, or
   * type parameters with variance, bounds and defaults.
   *
   * @param from the index of the {@code <}
   * @return the index after the {@code >}, or -1
   */
  int list(final int from) {
    if (!tokens.is(from, JavaScriptLexer.LessThan)) {
      return NONE;
    }
    int next = from + 1;
    while (next > 0 && !tokens.is(next, JavaScriptLexer.MoreThan)) {
      next = listItem(next);
      if (next > 0 && tokens.is(next, JavaScriptLexer.Comma)) {
        next++;
      } else if (next > 0 && !tokens.is(next, JavaScriptLexer.MoreThan)) {
        return NONE;
      }
    }
    return next > 0 ? next + TYPE_ARGUMENT_STEP : NONE;
  }

  /**
   * Returns the index after a predicate {@code %checks} or {@code %checks(...)} at {@code from}, or
   * {@code from} itself when there is none.
   *
   * @param from the index after a return type
   * @return the index after the predicate
   */
  int predicate(final int from) {
    if (!tokens.is(from, JavaScriptLexer.Modulus) || !tokens.isText(from + 1, "checks")) {
      return from;
    }
    final int after = from + 2;
    return tokens.is(after, JavaScriptLexer.OpenParen) && tokens.partner(after) > 0
        ? tokens.partner(after) + 1
        : after;
  }

  private int listItem(final int from) {
    int next = from;
    if (tokens.is(next, JavaScriptLexer.Plus) || tokens.is(next, JavaScriptLexer.Minus)) {
      next++;
    }
    next = type(next, false);
    if (next > 0
        && (tokens.is(next, JavaScriptLexer.Colon) || tokens.is(next, JavaScriptLexer.Extends))) {
      next = type(next + 1, false);
    }
    if (next > 0 && tokens.is(next, JavaScriptLexer.Assign)) {
      next = type(next + 1, false);
    }
    return next;
  }

  private int intersection(final int from, final boolean bare) {
    int next = from;
    if (tokens.is(next, JavaScriptLexer.BitAnd)) {
      next++;
    }
    next = prefix(next, bare);
    while (next > 0 && tokens.is(next, JavaScriptLexer.BitAnd)) {
      next = prefix(next + 1, bare);
    }
    return next;
  }

  private int prefix(final int from, final boolean bare) {
    if (tokens.is(from, JavaScriptLexer.QuestionMark)) {
      return prefix(from + 1, bare);
    }
    return postfix(from, bare);
  }

  private int postfix(final int from, final boolean bare) {
    int next = primaries.primary(from, bare);
    while (next > 0
        && tokens.is(next, JavaScriptLexer.OpenBracket)
        && tokens.sameLine(next - 1, next)) {
      next = tokens.is(next + 1, JavaScriptLexer.CloseBracket) ? next + 2 : primaries.after(next);
    }
    return next;
  }
}
