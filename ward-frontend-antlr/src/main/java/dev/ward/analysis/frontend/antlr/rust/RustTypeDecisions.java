package dev.ward.analysis.frontend.antlr.rust;

import java.util.List;
import java.util.Optional;

/**
 * The decisions of types that {@link RustQuickPrediction} answers. A type path is also a bound of
 * a trait object, and a {@code <} after a type path segment may also be a comparison after a cast,
 * so the adaptive prediction reads on until the context settles them.
 */
final class RustTypeDecisions {
  private RustTypeDecisions() {}

  /**
   * Reads the generic arguments after a segment of a type path.
   *
   * @param calls the rule that each alternative calls first
   * @return the decision, or empty for another decision of the rule
   */
  static Optional<RustDecisions.Decision> genericArguments(final List<Integer> calls) {
    final int arguments = calls.indexOf(RustParser.RULE_genericArgs) + 1;
    return arguments == 0 ? Optional.empty() : Optional.of(new GenericArguments(arguments));
  }

  /**
   * Reads the type without bounds that starts with a path.
   *
   * @param calls the rule that each alternative calls first
   * @return the decision, or empty when an alternative is missing
   */
  static Optional<RustDecisions.Decision> pathWithoutBounds(final List<Integer> calls) {
    final int bound = calls.indexOf(RustParser.RULE_traitObjectTypeOneBound) + 1;
    final int path = calls.indexOf(RustParser.RULE_typePath) + 1;
    return bound == 0 || path == 0
        ? Optional.empty()
        : Optional.of(new PathWithoutBounds(Math.min(bound, path)));
  }

  /**
   * Reads the type that starts with a path.
   *
   * @param calls the rule that each alternative calls first
   * @return the decision, or empty when an alternative is missing
   */
  static Optional<RustDecisions.Decision> pathType(final List<Integer> calls) {
    final int withoutBounds = calls.indexOf(RustParser.RULE_typeNoBounds) + 1;
    final int traitObject = calls.indexOf(RustParser.RULE_traitObjectType) + 1;
    return withoutBounds == 0 || traitObject == 0
        ? Optional.empty()
        : Optional.of(new PathType(Math.min(withoutBounds, traitObject)));
  }

  /**
   * The generic arguments after a segment of a type path. A {@code <} there opens them, as rustc
   * reads it: rustc rejects a comparison right after a cast such as {@code x as usize < y}.
   *
   * @param arguments the alternative that reads the generic arguments
   */
  record GenericArguments(int arguments) implements RustDecisions.Decision {
    @Override
    public int predict(final RustTokenCursor cursor) {
      return cursor.type() == RustParser.LT ? arguments : RustDecisions.UNDECIDED;
    }
  }

  /**
   * A type without bounds that starts with a path. The path reads as the one bound of a trait
   * object as well as a type path, and the trait object is the lower alternative; a {@code !} after
   * the path makes it a macro call.
   *
   * @param bound the alternative that reads a trait object with one bound
   */
  record PathWithoutBounds(int bound) implements RustDecisions.Decision {
    @Override
    public int predict(final RustTokenCursor cursor) {
      if (!RustScans.SEGMENTS.contains(cursor.type()) && cursor.type() != RustParser.PATHSEP) {
        return RustDecisions.UNDECIDED;
      }
      return skipSimplePath(cursor) && cursor.type() != RustParser.NOT
          ? bound
          : RustDecisions.UNDECIDED;
    }

    private static boolean skipSimplePath(final RustTokenCursor cursor) {
      RustScans.skipPathSeparator(cursor);
      while (RustScans.SEGMENTS.contains(cursor.type())) {
        cursor.advance();
        if (cursor.type() != RustParser.PATHSEP || cursor.nextType() == RustParser.LT) {
          return true;
        }
        cursor.advance();
      }
      return false;
    }
  }

  /**
   * A type that starts with a path: a type without bounds, unless a {@code +} after the path adds a
   * bound of a trait object.
   *
   * @param withoutBounds the alternative that reads a type without bounds
   */
  record PathType(int withoutBounds) implements RustDecisions.Decision {
    @Override
    public int predict(final RustTokenCursor cursor) {
      if (!RustScans.skipTypePath(cursor)) {
        return RustDecisions.UNDECIDED;
      }
      final int next = cursor.type();
      return next == RustParser.PLUS || next == RustParser.NOT
          ? RustDecisions.UNDECIDED
          : withoutBounds;
    }
  }
}
