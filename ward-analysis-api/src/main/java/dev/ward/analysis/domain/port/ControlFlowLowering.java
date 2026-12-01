package dev.ward.analysis.domain.port;

import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.ir.SyntaxNode;

/** Turns a parsed source unit into one control-flow graph per executable body. */
@FunctionalInterface
public interface ControlFlowLowering {
  /**
   * Lowers every body of the unit. A body whose constructs cannot be lowered is reported as a
   * failure and left out; the other bodies are still lowered.
   *
   * @param unit the source unit the tree was parsed from
   * @param tree the syntax tree of the unit
   * @return the graphs and the failures
   */
  ControlFlowResult lower(SourceUnit unit, SyntaxNode tree);

  /**
   * Returns this lowering for one run, with the facts the other files of the project give to the
   * bodies of a unit, such as the functions that never return. A lowering with no such source
   * returns itself.
   *
   * @param project what the run knows about its project
   * @return the lowering for that project, never null
   */
  default ControlFlowLowering forProject(final ProjectContext project) {
    return this;
  }

  /**
   * Returns a value that changes when the project facts this lowering added change, so a cached
   * result computed from the graphs is not reused after such a change.
   *
   * @return the digest, empty when the lowering adds no project facts
   */
  default String projectDigest() {
    return "";
  }
}
