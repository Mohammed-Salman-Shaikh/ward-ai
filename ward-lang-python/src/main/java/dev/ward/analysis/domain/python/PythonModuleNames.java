package dev.ward.analysis.domain.python;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The dotted names through which another file imports a file of the project. A file is named by its
 * path from the project root and, when it sits in a package, by its path below the first folder
 * without an {@code __init__.py}, so a {@code src} layout is found too.
 */
final class PythonModuleNames {
  private static final PythonProjectLayout ROOT = new PythonProjectLayout(List.of(""));
  private static final String SEPARATOR = "/";
  private static final String INIT = "/__init__.py";
  private static final String SUFFIX = ".py";
  private static final String DOT = ".";
  private static final String INIT_MODULE = "__init__";

  private PythonModuleNames() {}

  /** The names under which a file can be imported: from the project root and from its package. */
  static Set<String> of(final String path, final Set<String> paths) {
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
        INIT_MODULE.equals(below.get(below.size() - 1))
            ? below.subList(0, below.size() - 1)
            : below;
    return named.isEmpty() ? Optional.empty() : Optional.of(String.join(DOT, named));
  }
}
