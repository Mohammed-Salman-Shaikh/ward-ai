package dev.ward.analysis.domain.node;

import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.port.AnalysisFailedException;
import dev.ward.analysis.domain.port.ParseResult;
import dev.ward.analysis.domain.port.ProjectContext;
import java.util.HashSet;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * The functions of a project that return {@code never}, as {@code module.name} with the module as
 * {@link NodeModuleNames} names it, so a file that imports one by a relative path can look it up.
 * Only a file whose text has a {@code : never} return type is parsed.
 */
final class NodeProjectNever {
  private static final Logger LOG = Logger.getLogger(NodeProjectNever.class.getName());
  private static final Pattern MENTIONS = Pattern.compile(":\\s*never\\b");

  private NodeProjectNever() {}

  /** The {@code module.name} of every never-returning function of the TypeScript and JavaScript files. */
  static Set<String> of(final ProjectContext project) {
    final Set<String> names = new HashSet<>();
    for (final SourceUnit unit : project.units()) {
      if (isScript(unit) && MENTIONS.matcher(unit.text()).find()) {
        final String module = NodeModuleNames.of(unit.path());
        declared(project, unit).forEach(name -> names.add(module + "." + name));
      }
    }
    return names;
  }

  private static boolean isScript(final SourceUnit unit) {
    return unit.language() == AnalysisLanguage.TYPESCRIPT
        || unit.language() == AnalysisLanguage.JAVASCRIPT;
  }

  private static Set<String> declared(final ProjectContext project, final SourceUnit unit) {
    try {
      final ParseResult parsed = project.frontend().parse(unit);
      return parsed.diagnostics().isEmpty() ? NodeNeverCalls.declared(parsed.tree()) : Set.of();
    } catch (final AnalysisFailedException exception) {
      if (LOG.isLoggable(Level.FINE)) {
        LOG.log(Level.FINE, "event=never-skipped reason=unparsable");
      }
      return Set.of();
    }
  }
}
