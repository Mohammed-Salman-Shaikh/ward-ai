package dev.ward.analysis.frontend.antlr.rust;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.atn.DecisionState;
import org.antlr.v4.runtime.atn.StarBlockStartState;
import org.antlr.v4.runtime.atn.StarLoopEntryState;

/**
 * The decisions of {@code match} arms and {@code else} branches that {@link RustQuickPrediction}
 * answers. Whether an arm is the last one, and whether a block-like arm needs its comma, are known
 * only at the end of the arm, so the adaptive prediction reads every arm to its end, once more for
 * each {@code match} around it.
 */
final class RustBranchDecisions {
  /** Tokens that start the pattern of the next arm and cannot continue an expression. */
  private static final Set<Integer> PATTERN_STARTS =
      Set.of(
          RustParser.NON_KEYWORD_IDENTIFIER,
          RustParser.RAW_IDENTIFIER,
          RustParser.KW_SELFTYPE,
          RustParser.KW_CRATE,
          RustParser.KW_SUPER,
          RustParser.UNDERSCORE
      );

  private RustBranchDecisions() {}

  /**
   * The choice in {@code match} arms between one more arm before the last and the last arm, which
   * is the one followed by the closing {@code }}.
   *
   * @param more the alternative that reads an arm that is not the last
   * @param last the alternative that reads the last arm
   */
  record MatchArmContinues(int more, int last) implements RustDecisions.Decision {
    @Override
    public int predict(final RustTokenCursor cursor) {
      if (!skipToArmBody(cursor)) {
        return RustDecisions.UNDECIDED;
      }
      final boolean blockLike = RustBlockScans.BLOCK_LIKE.contains(cursor.type());
      if (blockLike ? !skipBlockLikeBody(cursor) : !skipExpressionBody(cursor)) {
        return RustDecisions.UNDECIDED;
      }
      if (cursor.type() == RustParser.COMMA) {
        cursor.advance();
      }
      if (cursor.type() == RustParser.RCURLYBRACE) {
        return last;
      }
      return PATTERN_STARTS.contains(cursor.type()) ? more : RustDecisions.UNDECIDED;
    }

    /** Skips a block-like body; only a comma, a brace or the next pattern may follow it. */
    private static boolean skipBlockLikeBody(final RustTokenCursor cursor) {
      if (!RustBlockScans.skipBlockLike(cursor)) {
        return false;
      }
      final int next = cursor.type();
      return next == RustParser.COMMA
          || next == RustParser.RCURLYBRACE
          || PATTERN_STARTS.contains(next);
    }

    /** Skips a body up to the comma or brace after it, outside brackets. */
    private static boolean skipExpressionBody(final RustTokenCursor cursor) {
      while (cursor.type() != RustParser.COMMA && cursor.type() != RustParser.RCURLYBRACE) {
        if (stopsScan(cursor.type())) {
          return false;
        }
        skipOne(cursor);
      }
      return true;
    }
  }

  /**
   * The body of an arm that is not the last: an expression and its comma, or a block-like
   * expression whose comma is optional. With the comma, both read the arm and the lower one wins.
   *
   * @param expression the alternative that reads an expression and its comma
   * @param blockLike the alternative that reads a block-like expression
   */
  record MatchArmBody(int expression, int blockLike) implements RustDecisions.Decision {
    @Override
    public int predict(final RustTokenCursor cursor) {
      if (!RustBlockScans.BLOCK_LIKE.contains(cursor.type()) || !RustBlockScans.skipBlockLike(
          cursor
      )) {
        return RustDecisions.UNDECIDED;
      }
      final int next = cursor.type();
      if (next == RustParser.COMMA) {
        return Math.min(expression, blockLike);
      }
      if (next == RustParser.DOT || next == RustParser.QUESTION) {
        return expression;
      }
      return PATTERN_STARTS.contains(next) ? blockLike : RustDecisions.UNDECIDED;
    }
  }

  /**
   * The optional {@code else} of an {@code if}: an {@code else} belongs to the nearest {@code if},
   * which no other reading of valid code leaves without it.
   *
   * @param branch the alternative that reads the {@code else} branch
   */
  record ElseBranch(int branch) implements RustDecisions.Decision {
    @Override
    public int predict(final RustTokenCursor cursor) {
      return cursor.type() == RustParser.KW_ELSE ? branch : RustDecisions.UNDECIDED;
    }
  }

  /**
   * Reads the choice between one more arm and the last arm.
   *
   * @param state the decision state in the rule {@code matchArms}
   * @return the decision, or empty for another decision of the rule
   */
  static Optional<RustDecisions.Decision> matchArmContinues(final DecisionState state) {
    if (!(state instanceof StarLoopEntryState)
        || state.getNumberOfTransitions() != RustAtnShapes.TWO_WAY) {
      return Optional.empty();
    }
    final int more =
        state.transition(0).target instanceof StarBlockStartState ? 1 : RustAtnShapes.TWO_WAY;
    return Optional.of(new MatchArmContinues(more, RustAtnShapes.TWO_WAY_SUM - more));
  }

  /**
   * Reads the body of an arm that is not the last.
   *
   * @param calls the rule that each alternative calls first
   * @return the decision, or empty when an alternative is missing
   */
  static Optional<RustDecisions.Decision> matchArmBody(final List<Integer> calls) {
    final int expression = calls.indexOf(RustParser.RULE_expression) + 1;
    final int blockLike = calls.indexOf(RustParser.RULE_expressionWithBlock) + 1;
    return expression == 0 || blockLike == 0
        ? Optional.empty()
        : Optional.of(new MatchArmBody(expression, blockLike));
  }

  /**
   * Reads the optional {@code else} of an {@code if}.
   *
   * @param state the decision state in the rule {@code ifExpression}
   * @return the decision, or empty for another decision of the rule
   */
  static Optional<RustDecisions.Decision> elseBranch(final DecisionState state) {
    final List<Integer> tokens = RustAtnShapes.alternatives(state, RustAtnShapes::firstToken);
    final int branch = tokens.indexOf(RustParser.KW_ELSE) + 1;
    return branch == 0 ? Optional.empty() : Optional.of(new ElseBranch(branch));
  }

  /** Skips the attributes, the pattern and the guard of an arm, and its {@code =>}. */
  private static boolean skipToArmBody(final RustTokenCursor cursor) {
    while (cursor.type() != RustParser.FATARROW) {
      if (stopsScan(cursor.type()) || cursor.type() == RustParser.COMMA) {
        return false;
      }
      skipOne(cursor);
    }
    cursor.advance();
    return true;
  }

  private static boolean stopsScan(final int type) {
    return type == Token.EOF
        || type == RustParser.SEMI
        || type == RustParser.RCURLYBRACE
        || type == RustParser.RPAREN
        || type == RustParser.RSQUAREBRACKET;
  }

  /** Skips one token, or a whole group when it opens one. */
  private static void skipOne(final RustTokenCursor cursor) {
    final int type = cursor.type();
    if (type == RustParser.LPAREN
        || type == RustParser.LSQUAREBRACKET
        || type == RustParser.LCURLYBRACE) {
      RustScans.skipGroup(cursor);
    } else {
      cursor.advance();
    }
  }
}
