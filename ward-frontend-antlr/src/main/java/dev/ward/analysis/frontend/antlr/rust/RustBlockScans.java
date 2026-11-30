package dev.ward.analysis.frontend.antlr.rust;

import java.util.Set;
import org.antlr.v4.runtime.Token;

/**
 * Scans over statements and block-like expressions for {@link RustQuickPrediction}: to the end of a
 * statement, and over an {@code if}, a {@code match}, a loop or a block to its closing brace.
 */
final class RustBlockScans {
  /** The keywords that start a block-like expression that ends at its closing brace. */
  static final Set<Integer> BLOCK_LIKE =
      Set.of(
          RustParser.LCURLYBRACE,
          RustParser.KW_UNSAFE,
          RustParser.KW_IF,
          RustParser.KW_MATCH,
          RustParser.KW_WHILE,
          RustParser.KW_FOR,
          RustParser.KW_LOOP
      );

  private RustBlockScans() {}

  /** Where a scan to the end of a statement stopped. */
  enum End {
    /** At a {@code ;} outside brackets. */
    SEMICOLON,
    /** At the {@code }} that closes the enclosing block. */
    BLOCK,
    /** Somewhere a quick scan does not decide. */
    UNKNOWN
  }

  /**
   * Scans a statement that does not start with a block-like expression to its end.
   *
   * @param cursor the cursor at the first token of the statement
   * @return the {@code ;} that ends a statement, the {@code }} that ends the block, or unknown
   */
  static End statementEnd(final RustTokenCursor cursor) {
    while (true) {
      final int type = cursor.type();
      if (type == RustParser.SEMI) {
        return End.SEMICOLON;
      }
      if (type == RustParser.RCURLYBRACE) {
        return End.BLOCK;
      }
      if (type == Token.EOF || RustScans.isClosing(type) || bracedMacro(cursor)) {
        return End.UNKNOWN;
      }
      if (RustScans.isOpening(type)) {
        RustScans.skipGroup(cursor);
      } else {
        cursor.advance();
      }
    }
  }

  /** A macro call in braces ends a statement without {@code ;}, so it is left undecided. */
  private static boolean bracedMacro(final RustTokenCursor cursor) {
    return cursor.type() == RustParser.NOT && cursor.nextType() == RustParser.LCURLYBRACE;
  }

  /**
   * Skips a block-like expression: a block, an unsafe block, an {@code if} with its {@code else}
   * branches, a {@code match} or a loop.
   *
   * @param cursor the cursor at its first token, one of {@link #BLOCK_LIKE}
   * @return whether the expression was skipped up to its last {@code }}
   */
  static boolean skipBlockLike(final RustTokenCursor cursor) {
    final int first = cursor.type();
    if (first == RustParser.LCURLYBRACE) {
      return RustScans.skipGroup(cursor);
    }
    if (first == RustParser.KW_UNSAFE) {
      cursor.advance();
      return cursor.type() == RustParser.LCURLYBRACE && RustScans.skipGroup(cursor);
    }
    if (!skipHeadAndBody(cursor)) {
      return false;
    }
    return first != RustParser.KW_IF || skipElse(cursor);
  }

  private static boolean skipElse(final RustTokenCursor cursor) {
    while (cursor.type() == RustParser.KW_ELSE) {
      cursor.advance();
      if (cursor.type() == RustParser.LCURLYBRACE) {
        return RustScans.skipGroup(cursor);
      }
      if (cursor.type() != RustParser.KW_IF || !skipHeadAndBody(cursor)) {
        return false;
      }
    }
    return true;
  }

  /**
   * Skips the keyword, the condition, scrutinee or pattern, and the braces of the body. A brace in
   * a pattern after {@code let} or {@code for}, as in {@code if let Point { x, y } = p}, belongs to
   * the pattern, up to the {@code =} or {@code in} that ends it.
   */
  private static boolean skipHeadAndBody(final RustTokenCursor cursor) {
    boolean pattern = cursor.type() == RustParser.KW_FOR;
    cursor.advance();
    while (cursor.type() != RustParser.LCURLYBRACE || pattern) {
      final int type = cursor.type();
      if (RustScans.isStop(type)) {
        return false;
      }
      pattern = patternAfter(type, pattern);
      if (RustScans.isOpening(type)) {
        RustScans.skipGroup(cursor);
      } else {
        cursor.advance();
      }
    }
    return RustScans.skipGroup(cursor);
  }

  private static boolean patternAfter(final int type, final boolean pattern) {
    if (type == RustParser.KW_LET) {
      return true;
    }
    return pattern && type != RustParser.EQ && type != RustParser.KW_IN;
  }
}
