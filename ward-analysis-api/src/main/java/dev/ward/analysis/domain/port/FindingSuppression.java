package dev.ward.analysis.domain.port;

import dev.ward.analysis.domain.ir.AnalysisFinding;
import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.ir.Span;
import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.List;
import java.util.function.Predicate;

/**
 * Reads what the source of one language declares acceptable, such as an attribute that allows a
 * lint on an item or test code that a rule leaves alone, so that the engine drops the findings of
 * the rules the declaration names.
 */
@FunctionalInterface
public interface FindingSuppression {
  /** A suppression that hides nothing, for a language that declares none. */
  FindingSuppression NONE = (unit, tree) -> (ruleId, span) -> false;

  /**
   * Reads the declarations of {@code unit}.
   *
   * @param unit the source unit
   * @param tree the syntax tree of the unit
   * @return what the unit declares acceptable
   */
  Declared read(SourceUnit unit, SyntaxNode tree);

  /**
   * Reads what the files of the whole run declare about each other, such as a parent module that
   * declares a file as test code, which no per-file run sees. The engine applies the result to the
   * findings of every file, also those that a cache supplied.
   *
   * @param units every unit of the run in this language
   * @return true for a finding that the project declares acceptable
   */
  default Predicate<AnalysisFinding> project(final List<SourceUnit> units) {
    return finding -> false;
  }

  /** The declarations of one unit. */
  @FunctionalInterface
  interface Declared {
    /**
     * Returns whether the unit declares the finding of {@code ruleId} at {@code span} acceptable.
     *
     * @param ruleId the id of the rule that reported the finding
     * @param span the region of the finding
     * @return true when the finding is not to be reported
     */
    boolean hides(String ruleId, Span span);
  }
}
