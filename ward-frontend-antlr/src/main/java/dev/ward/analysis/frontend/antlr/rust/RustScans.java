package dev.ward.analysis.frontend.antlr.rust;

import java.util.Set;
import org.antlr.v4.runtime.Token;

/**
 * Scans over balanced Rust tokens for {@link RustQuickPrediction}. Each scan moves the cursor and
 * returns whether the tokens had the expected shape; a scan that fails leaves the decision to the
 * adaptive prediction.
 */
final class RustScans {
  /** The tokens that may name one segment of a path. */
  static final Set<Integer> SEGMENTS =
      Set.of(
          RustParser.NON_KEYWORD_IDENTIFIER,
          RustParser.RAW_IDENTIFIER,
          RustParser.KW_MACRORULES,
          RustParser.KW_UNION,
          RustParser.KW_SUPER,
          RustParser.KW_SELFVALUE,
          RustParser.KW_SELFTYPE,
          RustParser.KW_CRATE,
          RustParser.KW_DOLLARCRATE
      );

  private RustScans() {}

  /**
   * Skips a path such as {@code a::b::<T>::c}, with generic arguments only after {@code ::}.
   *
   * @param cursor the cursor at the first token of the path
   * @return whether a path was skipped; the cursor is then after it
   */
  static boolean skipPath(final RustTokenCursor cursor) {
    skipPathSeparator(cursor);
    while (SEGMENTS.contains(cursor.type())) {
      cursor.advance();
      if (cursor.type() != RustParser.PATHSEP) {
        return true;
      }
      cursor.advance();
      if (cursor.type() == RustParser.LT) {
        if (!skipGenericArguments(cursor)) {
          return false;
        }
        if (cursor.type() != RustParser.PATHSEP) {
          return true;
        }
        cursor.advance();
      }
    }
    return false;
  }

  /**
   * Skips a type path such as {@code a::B<T>::C}, with or without {@code ::} before generic
   * arguments. A segment with parentheses, as in {@code Fn(A) -> B}, is not skipped.
   *
   * @param cursor the cursor at the first token of the path
   * @return whether a type path was skipped; the cursor is then after it
   */
  static boolean skipTypePath(final RustTokenCursor cursor) {
    skipPathSeparator(cursor);
    while (SEGMENTS.contains(cursor.type())) {
      cursor.advance();
      if (cursor.type() == RustParser.PATHSEP && cursor.nextType() == RustParser.LT) {
        cursor.advance();
      }
      if (cursor.type() == RustParser.LPAREN
          || cursor.type() == RustParser.LT && !skipGenericArguments(cursor)) {
        return false;
      }
      if (cursor.type() != RustParser.PATHSEP) {
        return true;
      }
      cursor.advance();
    }
    return false;
  }

  /**
   * Skips the {@code ::} that may start a path.
   *
   * @param cursor the cursor at the first token of the path
   */
  static void skipPathSeparator(final RustTokenCursor cursor) {
    if (cursor.type() == RustParser.PATHSEP) {
      cursor.advance();
    }
  }

  /**
   * Skips {@code <...>} up to the matching {@code >}, over nested brackets.
   *
   * @param cursor the cursor at the {@code <}
   * @return whether the brackets matched
   */
  static boolean skipGenericArguments(final RustTokenCursor cursor) {
    int depth = 0;
    do {
      final int type = cursor.type();
      if (isOpening(type)) {
        if (!skipGroup(cursor)) {
          return false;
        }
        continue;
      }
      if (isStop(type)) {
        return false;
      }
      depth += angleStep(type);
      cursor.advance();
    } while (depth > 0);
    return true;
  }

  private static int angleStep(final int type) {
    if (type == RustParser.LT) {
      return 1;
    }
    return type == RustParser.GT ? -1 : 0;
  }

  static boolean isStop(final int type) {
    return type == RustParser.SEMI || type == Token.EOF || isClosing(type);
  }

  /**
   * Skips a group in parentheses, brackets or braces, over nested groups.
   *
   * @param cursor the cursor at the opening token
   * @return whether the group closed before the end of the tokens
   */
  static boolean skipGroup(final RustTokenCursor cursor) {
    int depth = 0;
    do {
      final int type = cursor.type();
      if (type == Token.EOF) {
        return false;
      }
      if (isOpening(type)) {
        depth++;
      } else if (isClosing(type)) {
        depth--;
      }
      cursor.advance();
    } while (depth > 0);
    return true;
  }

  static boolean isOpening(final int type) {
    return type == RustParser.LPAREN
        || type == RustParser.LSQUAREBRACKET
        || type == RustParser.LCURLYBRACE;
  }

  static boolean isClosing(final int type) {
    return type == RustParser.RPAREN
        || type == RustParser.RSQUAREBRACKET
        || type == RustParser.RCURLYBRACE;
  }
}
