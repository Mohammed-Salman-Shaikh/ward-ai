package dev.ward.analysis.domain.python;

import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.port.AnalysisFailedException;
import dev.ward.analysis.domain.port.ParseResult;
import dev.ward.analysis.domain.port.ProjectContext;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * The Python files of a project that a scan reads, each parsed once and only when its text matches
 * the pattern the scan is looking for, so a scan of a large project parses a few files. A file
 * that does not parse is left out.
 */
final class PythonProjectFiles {
  private static final Logger LOG = Logger.getLogger(PythonProjectFiles.class.getName());
  private static final String NOTHING = "(?!)";
  private static final String ALTERNATIVE = "|";

  private final ProjectContext project;
  private final Set<String> paths = new HashSet<>();
  private final Map<String, Parsed> parsed = new HashMap<>();
  private final Set<String> unreadable = new HashSet<>();

  /**
   * One parsed file.
   *
   * @param tree the syntax tree
   * @param imports what the names bound by its imports stand for, relative ones resolved
   * @param modules the dotted names through which other files import it
   */
  record Parsed(SyntaxNode tree, Map<String, String> imports, Set<String> modules) {
    /** Copies the collections. */
    Parsed {
      imports = Map.copyOf(imports);
      modules = Set.copyOf(modules);
    }
  }

  PythonProjectFiles(final ProjectContext project) {
    this.project = project;
    project.units().forEach(unit -> paths.add(unit.path()));
  }

  /** Parses the Python files that were not read yet and whose text matches {@code pattern}. */
  void read(final Pattern pattern) {
    for (final SourceUnit unit : project.units()) {
      if (isUnread(unit) && pattern.matcher(unit.text()).find()) {
        readOne(unit);
      }
    }
  }

  private boolean isUnread(final SourceUnit unit) {
    return unit.language() == AnalysisLanguage.PYTHON
        && !parsed.containsKey(unit.path())
        && !unreadable.contains(unit.path());
  }

  /** The files read so far. */
  Collection<Parsed> files() {
    return List.copyOf(parsed.values());
  }

  /** The number of files read so far. */
  int count() {
    return parsed.size();
  }

  /**
   * The pattern that finds an import statement naming one of {@code qualified} by its last
   * segment, whether the names are on the line of the statement or in its parentheses; it matches
   * nothing for no names.
   */
  static String importing(final Collection<String> qualified) {
    if (qualified.isEmpty()) {
      return NOTHING;
    }
    final String names = alternatives(qualified);
    return "\\bimport\\b[^\\n(]*\\b(?:"
        + names
        + ")\\b"
        + ALTERNATIVE
        + "\\bimport\\s*\\([^)]*\\b(?:"
        + names
        + ")\\b";
  }

  /** The last segments of the dotted names, quoted and joined as regular expression alternatives. */
  static String alternatives(final Collection<String> qualified) {
    return qualified.stream()
        .map(name -> name.substring(name.lastIndexOf('.') + 1))
        .distinct()
        .sorted()
        .map(Pattern::quote)
        .collect(Collectors.joining(ALTERNATIVE));
  }

  private void readOne(final SourceUnit unit) {
    final Optional<SyntaxNode> tree = parse(unit);
    if (tree.isEmpty()) {
      unreadable.add(unit.path());
      return;
    }
    parsed.put(
        unit.path(),
        new Parsed(
            tree.get(),
            PythonImportAliases.of(tree.get(), unit.path()),
            PythonModuleNames.of(unit.path(), paths)
        )
    );
  }

  private Optional<SyntaxNode> parse(final SourceUnit unit) {
    try {
      final ParseResult result = project.frontend().parse(unit);
      return result.diagnostics().isEmpty() ? Optional.of(result.tree()) : Optional.empty();
    } catch (final AnalysisFailedException exception) {
      if (LOG.isLoggable(Level.FINE)) {
        LOG.log(Level.FINE, "event=project-file-skipped reason=unparsable");
      }
      return Optional.empty();
    }
  }
}
