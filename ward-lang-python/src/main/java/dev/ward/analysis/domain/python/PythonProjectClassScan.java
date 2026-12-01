package dev.ward.analysis.domain.python;

import dev.ward.analysis.domain.port.ProjectContext;
import dev.ward.analysis.domain.python.PythonProjectFiles.Parsed;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * Finds the classes of a project that derive from a base the scan looks for, by the dotted name
 * through which other files import them, with their bases resolved through the imports of the file
 * that declares them, relative imports and re-exports of a package included. A file is parsed only
 * when a class header names a base the scan looks for, or a class it already found. Classes
 * defined directly in a module are found; a class nested in a function or an {@code if} is not.
 */
final class PythonProjectClassScan {
  private static final Logger LOG = Logger.getLogger(PythonProjectClassScan.class.getName());
  private static final String EXCEPTIONS =
      "\\w*(?:Exception|Error|Warning)|KeyboardInterrupt|SystemExit|GeneratorExit"
          + "|StopIteration|StopAsyncIteration";
  private static final String TEST_CASES = "TestCase|IsolatedAsyncioTestCase";
  private static final String DOT = ".";

  private PythonProjectClassScan() {}

  /** The classes of the project that derive from a built-in or library exception. */
  static Map<String, List<String>> exceptions(final ProjectContext project) {
    return of(project, EXCEPTIONS);
  }

  /** The dotted names of the classes of the project that derive from a test case. */
  static Set<String> testCases(final ProjectContext project) {
    return PythonProjectClasses.derivedFrom(of(project, TEST_CASES), PythonTestCases.ROOTS);
  }

  private static Map<String, List<String>> of(final ProjectContext project, final String seed) {
    final PythonProjectFiles files = new PythonProjectFiles(project);
    final Map<String, List<String>> classes = new HashMap<>();
    files.read(interesting(seed, classes));
    boolean grew = true;
    while (grew) {
      final int known = classes.size() + files.count();
      files.files().forEach(file -> collect(file, classes));
      files.read(interesting(seed, classes));
      grew = classes.size() + files.count() > known;
    }
    if (LOG.isLoggable(Level.FINE)) {
      LOG.fine(
          "event=python-project-classes files=" + files.count() + " classes=" + classes.size()
      );
    }
    return Map.copyOf(classes);
  }

  /** A class header with a base the scan looks for, or an import of a class it found. */
  private static Pattern interesting(final String seed, final Map<String, List<String>> classes) {
    final String names =
        classes.isEmpty() ? seed : seed + "|" + PythonProjectFiles.alternatives(classes.keySet());
    return Pattern.compile(
        "(?m)^[ \\t]*class[ \\t]+\\w+[ \\t]*\\([^)]*\\b(?:"
            + names
            + ")\\b|"
            + PythonProjectFiles.importing(classes.keySet())
    );
  }

  private static void collect(final Parsed file, final Map<String, List<String>> classes) {
    final Map<String, List<String>> declared = PythonClassBases.topLevel(file.tree());
    for (final String module : file.modules()) {
      declared.forEach(
          (name, bases) ->
              classes.put(module + DOT + name, resolved(bases, file, module, declared.keySet()))
      );
      file.imports().forEach((alias, target) -> reExport(module + DOT + alias, target, classes));
    }
  }

  private static void reExport(
      final String name,
      final String target,
      final Map<String,
      List<String>> classes
  ) {
    if (PythonProjectClasses.declares(classes, target)) {
      classes.putIfAbsent(
          name,
          PythonProjectClasses.alias(PythonProjectClasses.canonical(classes, target))
      );
    }
  }

  /** The bases by dotted name: through an import, or as a class of the same module, or as written. */
  private static List<String> resolved(
      final List<String> bases,
      final Parsed file,
      final String module,
      final Set<String> local
  ) {
    return bases.stream()
        .map(
            base -> PythonProjectClasses.qualify(base, file.imports())
                .orElseGet(() -> local.contains(base) ? module + DOT + base : base)
        )
        .toList();
  }
}
