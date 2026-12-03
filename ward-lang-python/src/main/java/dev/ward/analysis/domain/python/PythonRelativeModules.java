package dev.ward.analysis.domain.python;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Turns the module of a {@code from} import as written, with its leading dots, into the dotted
 * name of the project path it stands for. The directory of the importing file is the package of a
 * relative import, so {@code from ..x import y} in {@code a/b/c.py} reaches {@code a.x}. A name that
 * climbs above the project root has no such name.
 */
final class PythonRelativeModules {
  private static final String DOT = ".";
  private static final String SEPARATOR = "/";

  private PythonRelativeModules() {}

  /**
   * The absolute dotted module of {@code written} for a file at {@code path}, which is empty for a
   * relative name that leaves the project. An absolute name is returned as it is.
   */
  static Optional<String> absolute(final String written, final String path) {
    final int level = leadingDots(written);
    if (level == 0) {
      return written.isEmpty() ? Optional.empty() : Optional.of(written);
    }
    final List<String> directory = directory(path);
    final int climb = level - 1;
    if (climb > directory.size()) {
      return Optional.empty();
    }
    final String base = String.join(DOT, directory.subList(0, directory.size() - climb));
    final String rest = written.substring(level);
    return Optional.of(base.isEmpty() || rest.isEmpty() ? base + rest : base + DOT + rest);
  }

  private static int leadingDots(final String written) {
    int dots = 0;
    while (dots < written.length() && written.charAt(dots) == '.') {
      dots++;
    }
    return dots;
  }

  private static List<String> directory(final String path) {
    final int slash = path.lastIndexOf(SEPARATOR);
    return slash < 0
        ? List.of()
        : Arrays.stream(path.substring(0, slash).split(SEPARATOR))
            .filter(segment -> !segment.isEmpty())
            .toList();
  }
}
