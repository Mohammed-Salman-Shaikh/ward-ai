package dev.ward.analysis.domain.port;

import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.scope.UnitScopes;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Builds the lexical scopes of the source units of one language, following that language's own
 * scoping rules.
 */
public interface ScopeAnalysis {
  /**
   * Builds the scopes of {@code unit}. The result depends on the unit alone, so it may be cached by
   * the unit's content.
   *
   * @param unit the source unit
   * @param tree the syntax tree of the unit
   * @return the scopes, bindings and resolved references of the unit
   */
  UnitScopes analyze(SourceUnit unit, SyntaxNode tree);

  /**
   * Returns the names the language provides without a declaration.
   *
   * @param environments the environments to include, such as {@code browser} or {@code node}; empty
   *     means the language's defaults
   * @return the built-in names, never null
   * @throws AnalysisFailedException if an environment is not known to the language
   */
  Set<String> builtins(Set<String> environments);

  /**
   * Returns this analysis for one run, with the names the project declares outside any unit, such
   * as ambient declarations and the globals of a lint config. An analysis with no such source
   * returns itself.
   *
   * @param project what the run knows about its project
   * @return the analysis for that project, never null
   */
  default ScopeAnalysis forProject(final ProjectContext project) {
    return this;
  }

  /**
   * Returns a value that changes when the project names this analysis added change, so a cached
   * result of a rule that reads them is not reused after such a change.
   *
   * @return the digest, empty when the analysis adds no project names
   */
  default String projectDigest() {
    return "";
  }

  /**
   * Returns the classes the project declares outside the unit a rule reads, by the dotted name
   * through which a file imports each class, with the dotted names of its bases, for a rule that
   * follows a class hierarchy across files. A name that is only a re-export of a class has one
   * base, which starts with {@code =} and names that class. An analysis with no such source
   * returns none.
   *
   * @return the bases by class name, never null
   */
  default Map<String, List<String>> projectClassBases() {
    return Map.of();
  }
}
