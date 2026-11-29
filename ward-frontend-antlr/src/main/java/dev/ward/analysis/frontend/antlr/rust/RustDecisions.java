package dev.ward.analysis.frontend.antlr.rust;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.atn.BasicBlockStartState;
import org.antlr.v4.runtime.atn.DecisionState;
import org.antlr.v4.runtime.atn.StarBlockStartState;

/**
 * The decisions of the Rust grammar that {@link RustQuickPrediction} answers. Where two
 * alternatives both read the tokens, the adaptive prediction takes the lower one, and so does each
 * answer here.
 */
final class RustDecisions {
  /** No quick answer: the adaptive prediction decides. */
  static final int UNDECIDED = 0;

  /**
   * Tokens that start a statement and cannot continue an expression, so a block-like expression
   * before one of them ends its statement.
   */
  private static final Set<Integer> STATEMENT_STARTS =
      Set.of(
          RustParser.NON_KEYWORD_IDENTIFIER,
          RustParser.RAW_IDENTIFIER,
          RustParser.KW_SELFVALUE,
          RustParser.KW_SELFTYPE,
          RustParser.KW_SUPER,
          RustParser.KW_CRATE,
          RustParser.KW_LET,
          RustParser.KW_IF,
          RustParser.KW_MATCH,
          RustParser.KW_WHILE,
          RustParser.KW_FOR,
          RustParser.KW_LOOP,
          RustParser.KW_RETURN,
          RustParser.KW_BREAK,
          RustParser.KW_CONTINUE,
          RustParser.KW_FN,
          RustParser.KW_USE,
          RustParser.KW_STRUCT,
          RustParser.KW_ENUM,
          RustParser.KW_IMPL,
          RustParser.KW_TRAIT,
          RustParser.POUND
      );

  /** Tokens that start an expression statement that a quick scan reads to its end. */
  private static final Set<Integer> SCANNED_STARTS =
      Set.of(
          RustParser.NON_KEYWORD_IDENTIFIER,
          RustParser.RAW_IDENTIFIER,
          RustParser.KW_SELFVALUE,
          RustParser.KW_SELFTYPE,
          RustParser.KW_SUPER,
          RustParser.KW_CRATE,
          RustParser.KW_DOLLARCRATE,
          RustParser.PATHSEP,
          RustParser.LPAREN,
          RustParser.LSQUAREBRACKET,
          RustParser.AND,
          RustParser.ANDAND,
          RustParser.STAR,
          RustParser.MINUS,
          RustParser.NOT,
          RustParser.KW_LET,
          RustParser.KW_RETURN,
          RustParser.KW_BREAK,
          RustParser.KW_CONTINUE,
          RustParser.STRING_LITERAL,
          RustParser.INTEGER_LITERAL
      );

  /** Tokens after a path at the start of a statement that continue an expression. */
  private static final Set<Integer> EXPRESSION_CONTINUATIONS =
      Set.of(
          RustParser.DOT,
          RustParser.LPAREN,
          RustParser.LSQUAREBRACKET,
          RustParser.QUESTION,
          RustParser.EQ,
          RustParser.PLUSEQ,
          RustParser.MINUSEQ,
          RustParser.STAREQ,
          RustParser.SLASHEQ,
          RustParser.PERCENTEQ,
          RustParser.ANDEQ,
          RustParser.OREQ,
          RustParser.CARETEQ
      );

  /**
   * Tokens after a block-like expression that continue it as a binary operator or a call, and
   * also start a statement of their own; with a {@code ;} ahead both readings parse.
   */
  private static final Set<Integer> AMBIGUOUS_OPERATORS =
      Set.of(
          RustParser.STAR,
          RustParser.MINUS,
          RustParser.AND,
          RustParser.ANDAND,
          RustParser.LPAREN,
          RustParser.LSQUAREBRACKET,
          RustParser.DOTDOT
      );

  /** Tokens that name a field. */
  private static final Set<Integer> IDENTIFIERS =
      Set.of(
          RustParser.NON_KEYWORD_IDENTIFIER,
          RustParser.RAW_IDENTIFIER,
          RustParser.KW_MACRORULES,
          RustParser.KW_UNION
      );

  private RustDecisions() {}

  /** One decision of the grammar that the first tokens may settle. */
  @FunctionalInterface
  interface Decision {
    /**
     * Answers the decision.
     *
     * @param cursor the cursor at the first token of the decision
     * @return the alternative, or {@link #UNDECIDED}
     */
    int predict(RustTokenCursor cursor);
  }

  /**
   * The choice in {@code statements} between one more statement and the expression that ends the
   * block: a statement ends at a {@code ;}, the expression at the closing {@code }}.
   *
   * @param statement the alternative that reads a statement
   * @param tail the alternative that reads the expression or leaves the rule
   */
  record StatementOrTail(int statement, int tail) implements Decision {
    @Override
    public int predict(final RustTokenCursor cursor) {
      final int first = cursor.type();
      if (RustBlockScans.BLOCK_LIKE.contains(first)) {
        return afterBlockLike(cursor, Math.min(statement, tail));
      }
      if (!SCANNED_STARTS.contains(first)) {
        return UNDECIDED;
      }
      return switch (RustBlockScans.statementEnd(cursor)) {
        case SEMICOLON -> statement;
        case BLOCK -> tail;
        default -> UNDECIDED;
      };
    }

    /** A block-like statement before {@code }} may also be the expression; the lower one wins. */
    private int afterBlockLike(final RustTokenCursor cursor, final int either) {
      if (!skipBlockLike(cursor)) {
        return UNDECIDED;
      }
      final int next = cursor.type();
      if (next == RustParser.RCURLYBRACE) {
        return either;
      }
      if (next == RustParser.SEMI || STATEMENT_STARTS.contains(next)) {
        return statement;
      }
      return continued(cursor, next, either);
    }

    /**
     * A member or an operator after the block-like expression: with a {@code ;} ahead the whole is
     * a statement, and before {@code }} a member makes it the expression of the block.
     */
    private int continued(final RustTokenCursor cursor, final int next, final int either) {
      final boolean member = next == RustParser.DOT || next == RustParser.QUESTION;
      if (!member && !AMBIGUOUS_OPERATORS.contains(next)) {
        return UNDECIDED;
      }
      return switch (RustBlockScans.statementEnd(cursor)) {
        case SEMICOLON -> statement;
        case BLOCK -> member ? tail : either;
        default -> UNDECIDED;
      };
    }
  }

  /**
   * The kind of a statement: an item, a {@code let} statement or an expression statement. A macro
   * call followed by {@code ;} reads as an item, the lowest of the alternatives that read it.
   *
   * @param item the alternative that reads an item
   * @param let the alternative that reads a {@code let} statement
   * @param expression the alternative that reads an expression statement
   */
  record StatementKind(int item, int let, int expression) implements Decision {
    @Override
    public int predict(final RustTokenCursor cursor) {
      final int first = cursor.type();
      if (first == RustParser.KW_LET) {
        return letWithoutAlternatives(cursor) ? Math.min(let, expression) : UNDECIDED;
      }
      if (first == RustParser.KW_UNION || first == RustParser.KW_MACRORULES) {
        return UNDECIDED;
      }
      if (!RustScans.skipPath(cursor)) {
        return UNDECIDED;
      }
      if (cursor.type() == RustParser.NOT) {
        return macroStatement(cursor);
      }
      return EXPRESSION_CONTINUATIONS.contains(cursor.type()) ? expression : UNDECIDED;
    }

    private int macroStatement(final RustTokenCursor cursor) {
      cursor.advance();
      final int open = cursor.type();
      final boolean delimited =
          open == RustParser.LPAREN
              || open == RustParser.LSQUAREBRACKET
              || open == RustParser.LCURLYBRACE;
      if (!delimited || !RustScans.skipGroup(cursor)) {
        return UNDECIDED;
      }
      return cursor.type() == RustParser.SEMI ? item : UNDECIDED;
    }

    /**
     * Tells whether the pattern of a {@code let} has no {@code |} outside brackets, so that the
     * {@code let} statement reads it as well as the {@code let} expression does.
     */
    private static boolean letWithoutAlternatives(final RustTokenCursor cursor) {
      cursor.advance();
      while (!endsPattern(cursor.type())) {
        final int type = cursor.type();
        if (type == RustParser.OR || type == RustParser.OROR || type == Token.EOF) {
          return false;
        }
        if (type == RustParser.LPAREN
            || type == RustParser.LSQUAREBRACKET
            || type == RustParser.LCURLYBRACE) {
          RustScans.skipGroup(cursor);
        } else {
          cursor.advance();
        }
      }
      return true;
    }

    private static boolean endsPattern(final int type) {
      return type == RustParser.EQ || type == RustParser.COLON || type == RustParser.SEMI;
    }
  }

  /**
   * The choice in {@code expressionStatement} between an expression with {@code ;} and a
   * block-like expression, whose {@code ;} is optional.
   *
   * @param expression the alternative that reads an expression and {@code ;}
   * @param blockLike the alternative that reads a block-like expression
   */
  record ExpressionStatementKind(int expression, int blockLike) implements Decision {
    @Override
    public int predict(final RustTokenCursor cursor) {
      if (!RustBlockScans.BLOCK_LIKE.contains(cursor.type()) || !skipBlockLike(cursor)) {
        return UNDECIDED;
      }
      final int next = cursor.type();
      if (next == RustParser.SEMI) {
        return Math.min(expression, blockLike);
      }
      if (next == RustParser.DOT || next == RustParser.QUESTION) {
        return expression;
      }
      if (next == RustParser.RCURLYBRACE || STATEMENT_STARTS.contains(next)) {
        return blockLike;
      }
      return AMBIGUOUS_OPERATORS.contains(next) ? continued(cursor) : UNDECIDED;
    }

    /** An operator after the block-like expression continues it when a {@code ;} is ahead. */
    private int continued(final RustTokenCursor cursor) {
      return switch (RustBlockScans.statementEnd(cursor)) {
        case SEMICOLON -> Math.min(expression, blockLike);
        case BLOCK -> blockLike;
        default -> UNDECIDED;
      };
    }
  }

  /**
   * The first alternative of an expression that starts with a path: a path expression, unless a
   * brace may open a struct expression or a {@code !} a macro call.
   *
   * @param path the alternative that reads a path expression
   */
  record PrimaryPath(int path) implements Decision {
    @Override
    public int predict(final RustTokenCursor cursor) {
      if (!RustScans.skipPath(cursor)) {
        return UNDECIDED;
      }
      final int next = cursor.type();
      return next == RustParser.LCURLYBRACE || next == RustParser.NOT ? UNDECIDED : path;
    }
  }

  /**
   * The suffix after a dot: a method call when a name and {@code (} follow, a field when only a
   * name follows, a tuple index when a number follows.
   *
   * @param method the alternative of the method call
   * @param field the alternative of the field
   * @param tuple the alternative of the tuple index
   */
  record DotSuffix(int method, int field, int tuple) implements Decision {
    @Override
    public int predict(final RustTokenCursor cursor) {
      if (cursor.type() != RustParser.DOT) {
        return UNDECIDED;
      }
      cursor.advance();
      final int name = cursor.type();
      if (name == RustParser.INTEGER_LITERAL) {
        return tuple;
      }
      final int next = cursor.nextType();
      if (RustScans.SEGMENTS.contains(name) && next == RustParser.LPAREN) {
        return method;
      }
      return IDENTIFIERS.contains(name) && next != RustParser.PATHSEP ? field : UNDECIDED;
    }
  }

  /**
   * Reads the choice between a statement and the expression that ends the block.
   *
   * @param calls the rule that each alternative calls first
   * @return the decision, or empty for another decision of {@code statements}
   */
  static Optional<Decision> statementOrTail(final List<Integer> calls) {
    final int statement = calls.indexOf(RustParser.RULE_statement) + 1;
    if (calls.size() != RustAtnShapes.TWO_WAY || statement == 0) {
      return Optional.empty();
    }
    return Optional.of(new StatementOrTail(statement, RustAtnShapes.TWO_WAY_SUM - statement));
  }

  /**
   * Reads the kind of a statement.
   *
   * @param calls the rule that each alternative calls first
   * @return the decision, or empty when an alternative is missing
   */
  static Optional<Decision> statementKind(final List<Integer> calls) {
    final int item = calls.indexOf(RustParser.RULE_item) + 1;
    final int let = calls.indexOf(RustParser.RULE_letStatement) + 1;
    final int expression = calls.indexOf(RustParser.RULE_expressionStatement) + 1;
    if (item == 0 || let == 0 || expression == 0) {
      return Optional.empty();
    }
    return Optional.of(new StatementKind(item, let, expression));
  }

  /**
   * Reads the kind of an expression statement.
   *
   * @param calls the rule that each alternative calls first
   * @return the decision, or empty when an alternative is missing
   */
  static Optional<Decision> expressionStatementKind(final List<Integer> calls) {
    final int expression = calls.indexOf(RustParser.RULE_expression) + 1;
    final int blockLike = calls.indexOf(RustParser.RULE_expressionWithBlock) + 1;
    if (expression == 0 || blockLike == 0) {
      return Optional.empty();
    }
    return Optional.of(new ExpressionStatementKind(expression, blockLike));
  }

  /**
   * Reads the first alternative of an expression, or the suffix after a dot.
   *
   * @param state the decision state in the rule {@code expression}
   * @param calls the rule that each alternative calls first
   * @return the decision, or empty for another decision of {@code expression}
   */
  static Optional<Decision> expressionDecision(
      final DecisionState state,
      final List<Integer> calls
  ) {
    if (state instanceof BasicBlockStartState
        && calls.contains(RustParser.RULE_structExpression)) {
      return Optional.of(new PrimaryPath(calls.indexOf(RustParser.RULE_pathExpression) + 1));
    }
    if (!(state instanceof StarBlockStartState)) {
      return Optional.empty();
    }
    final List<Integer> afterDot = RustAtnShapes.alternatives(state, RustAtnShapes::callAfterDot);
    final int method = afterDot.indexOf(RustParser.RULE_pathExprSegment) + 1;
    final int field = afterDot.indexOf(RustParser.RULE_identifier) + 1;
    final int tuple = afterDot.indexOf(RustParser.RULE_tupleIndex) + 1;
    if (method == 0 || field == 0 || tuple == 0) {
      return Optional.empty();
    }
    return Optional.of(new DotSuffix(method, field, tuple));
  }

  /** Skips a block-like expression; an {@code unsafe} that is not a block is left undecided. */
  private static boolean skipBlockLike(final RustTokenCursor cursor) {
    final boolean unsafeItem =
        cursor.type() == RustParser.KW_UNSAFE && cursor.nextType() != RustParser.LCURLYBRACE;
    return !unsafeItem && RustBlockScans.skipBlockLike(cursor);
  }
}
