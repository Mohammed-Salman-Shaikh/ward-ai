package dev.ward.analysis.domain.python;

import dev.ward.analysis.domain.port.ProjectContext;
import dev.ward.analysis.domain.python.PythonProjectFiles.Parsed;
import java.util.HashSet;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * The functions of a project that never return, by the dotted name through which another file
 * imports them: {@code def fail() -> NoReturn} in {@code pkg/outcomes.py} is {@code
 * pkg.outcomes.fail}. A file is named by its path from the project root and, when it sits in a
 * package, by its path below the first folder without an {@code __init__.py}, so a {@code src}
 * layout is found too. Only a file that mentions {@code NoReturn} or {@code Never}, or that imports
 * a function found this way, is parsed. A name a module imports from a module with such a function
 * is such a function of that module too, so a package's {@code __init__.py} that re-exports it
 * makes {@code pkg.fail} one, and relative imports are followed. shortcut: an import inside a
 * function counts as a re-export of its module; upgrade by reading the top-level statements only.
 */
final class PythonProjectNoReturn {
  private static final Logger LOG = Logger.getLogger(PythonProjectNoReturn.class.getName());
  private static final Pattern MENTIONS = Pattern.compile("\\b(NoReturn|Never)\\b");
  private static final String DOT = ".";

  private PythonProjectNoReturn() {}

  /** The dotted names of the never-returning functions of every Python file of the project. */
  static Set<String> of(final ProjectContext project) {
    final PythonProjectFiles files = new PythonProjectFiles(project);
    files.read(MENTIONS);
    final Set<String> names = new HashSet<>();
    boolean grew = true;
    while (grew) {
      final int known = names.size() + files.count();
      files.files().forEach(file -> collect(file, names));
      files.read(Pattern.compile(PythonProjectFiles.importing(names)));
      grew = names.size() + files.count() > known;
    }
    if (LOG.isLoggable(Level.FINE)) {
      LOG.fine("event=python-project-no-return files=" + files.count() + " names=" + names.size());
    }
    return names;
  }

  private static void collect(final Parsed file, final Set<String> names) {
    final Set<String> declared = PythonNoReturnCalls.declared(file.tree(), file.imports());
    for (final String module : file.modules()) {
      declared.forEach(name -> names.add(module + DOT + name));
      file.imports().forEach(
          (alias, target) -> {
            if (names.contains(target)) {
              names.add(module + DOT + alias);
            }
          }
      );
    }
  }
}
