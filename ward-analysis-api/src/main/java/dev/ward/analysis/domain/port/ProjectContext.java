package dev.ward.analysis.domain.port;

import dev.ward.analysis.domain.ir.SourceUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * What a run knows about its whole project, for a scope analysis that reads names the project
 * declares outside the unit it analyzes.
 *
 * @param units every source unit of the run
 * @param files the text of the manifest and config files of the run, by project-relative path
 * @param frontend the parser of the units
 */
public record ProjectContext(
    List<SourceUnit> units,
    Map<String,
    String> files,
    LanguageFrontend frontend
) {
  /**
   * Copies the collections.
   *
   * @throws NullPointerException if a field is missing
   */
  public ProjectContext {
    Objects.requireNonNull(frontend, "frontend");
    units = List.copyOf(units);
    files = Map.copyOf(files);
  }
}
