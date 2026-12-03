package dev.ward.application.gate;

import dev.ward.analysis.application.rule.FrontendSupport;
import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.port.ProjectContext;
import dev.ward.analysis.domain.rule.ProjectFiles;
import dev.ward.analysis.domain.types.CachedTypeFacts;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * Gives each language's scope analysis what the run knows about the whole project, such as the
 * ambient declarations and lint-config globals that make a name defined without a declaration in
 * the unit that uses it.
 */
final class ProjectScopes {
  private static final Logger LOGGER = Logger.getLogger(ProjectScopes.class.getName());

  private ProjectScopes() {}

  /** The frontends with scope analyses that know the project's own names. */
  static List<FrontendSupport> of(
      final List<FrontendSupport> frontends,
      final List<SourceUnit> units,
      final ProjectFiles files
  ) {
    final Map<String, String> texts = new TreeMap<>();
    files.paths().forEach(path -> files.text(path).ifPresent(text -> texts.put(path, text)));
    final List<FrontendSupport> scoped =
        frontends.stream()
            .map(
                frontend -> frontend.forProject(
                    new ProjectContext(units, texts, frontend.frontend())
                )
            )
            .toList();
    if (LOGGER.isLoggable(Level.FINE)) {
      LOGGER.fine("event=project-scopes-built frontends=" + scoped.size());
    }
    return scoped;
  }

  /**
   * The engine version joined with the project names the frontends added, so a cached result is not
   * reused after a global is declared or removed.
   */
  static String version(final String engineVersion, final List<FrontendSupport> frontends) {
    final String digest =
        frontends.stream()
            .map(
                frontend -> frontend.scopes().projectDigest() + frontend.lowering().projectDigest()
            )
            .collect(Collectors.joining("|"));
    return digest.replace(
        "|",
        ""
    ).isEmpty() ? engineVersion : engineVersion + "+" + CachedTypeFacts.sha256(digest);
  }
}
