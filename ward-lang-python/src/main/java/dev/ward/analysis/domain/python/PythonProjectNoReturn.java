package dev.ward.analysis.domain.python;

import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.port.AnalysisFailedException;
import dev.ward.analysis.domain.port.ParseResult;
import dev.ward.analysis.domain.port.ProjectContext;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * The functions of a project that never return, by the dotted name through which another file
 * imports them: {@code def fail() -> NoReturn} in {@code pkg/outcomes.py} is {@code
 * pkg.outcomes.fail}. A file is named by its path from the project root and, when it sits in a
 * package, by its path below the first folder without an {@code __init__.py}, so a {@code src}
 * layout is found too. Only a file that mentions {@code NoReturn} or {@code Never} is parsed.
 * Re-exports and relative imports are not followed.
 */
final class PythonProjectNoReturn {
  private static final Logger LOG = Logger.getLogger(PythonProjectNoReturn.class.getName());
  private static final Pattern MENTIONS = Pattern.compile("\\b(NoReturn|Never)\\b");
  private static final PythonProjectLayout ROOT = new PythonProjectLayout(List.of(""));
  private static final String SEPARATOR = "/";
  private static final String INIT = "/__init__.py";
  private static final String SUFFIX = ".py";
  private static final String DOT = ".";

  private PythonProjectNoReturn() {}

  /** The dotted names of the never-returning functions of every Python file of the project. */
  static Set<String> of(final ProjectContext project) {
    final Set<String> paths = new HashSet<>();
    project.units().forEach(unit -> paths.add(unit.path()));
    final Set<String> names = new HashSet<>();
    for (final SourceUnit unit : project.units()) {
      if (unit.language() == AnalysisLanguage.PYTHON && MENTIONS.matcher(unit.text()).find()) {
        final Set<String> declared = declared(project, unit);
        modules(unit.path(), paths).forEach(
            module -> declared.forEach(name -> names.add(module + DOT + name))
        );
      }
    }
    return names;
  }

  private static Set<String> declared(final ProjectContext project, final SourceUnit unit) {
    try {
      final ParseResult parsed = project.frontend().parse(unit);
      return parsed.diagnostics().isEmpty()
          ? PythonNoReturnCalls.declared(parsed.tree(), PythonImportAliases.of(parsed.tree()))
          : Set.of();
    } catch (final AnalysisFailedException exception) {
      if (LOG.isLoggable(Level.FINE)) {
        LOG.log(Level.FINE, "event=no-return-skipped reason=unparsable");
      }
      return Set.of();
    }
  }

  /** The names under which a file can be imported: from the project root and from its package. */
  private static Set<String> modules(final String path, final Set<String> paths) {
    final Set<String> modules = new HashSet<>();
    ROOT.moduleOf(path).map(PythonModule::name).ifPresent(modules::add);
    packageModule(path, paths).ifPresent(modules::add);
    return modules;
  }

  private static Optional<String> packageModule(final String path, final Set<String> paths) {
    if (!path.endsWith(SUFFIX)) {
      return Optional.empty();
    }
    final String[] parts = path.substring(0, path.length() - SUFFIX.length()).split(SEPARATOR);
    int first = parts.length - 1;
    for (int folder = parts.length - 2; folder >= 0; folder--) {
      final String init = String.join(SEPARATOR, List.of(parts).subList(0, folder + 1)) + INIT;
      if (!paths.contains(init)) {
        break;
      }
      first = folder;
    }
    final List<String> below = List.of(parts).subList(first, parts.length);
    final List<String> named =
        "__init__".equals(below.get(below.size() - 1))
            ? below.subList(0, below.size() - 1)
            : below;
    return named.isEmpty()
        ? Optional.empty()
        : Optional.of(String.join(DOT, named));
  }
}
