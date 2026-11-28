package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.ir.Span;
import dev.ward.analysis.domain.types.CallTarget;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/** Finds where one nullness rule reports in a file. */
@FunctionalInterface
public interface NullFinder {
  /**
   * The file as the finders read it.
   *
   * @param root the syntax tree
   * @param types the types of the file
   * @param targets the resolved target of the call at a span, which may be in another file
   */
  record Unit(
      SyntaxNode root,
      List<NullModel.Type> types,
      Function<Span,
      Optional<CallTarget>> targets
  ) {
    /** Copies the types. */
    public Unit {
      types = List.copyOf(types);
    }

    /** A unit that knows no call target outside its own file. */
    public Unit(final SyntaxNode root, final List<NullModel.Type> types) {
      this(root, types, span -> Optional.empty());
    }
  }

  /** Returns the hits in {@code unit}, in source order. */
  List<NullHit> find(Unit unit);
}
