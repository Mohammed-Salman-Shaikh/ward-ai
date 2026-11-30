package dev.ward.analysis.domain.rust;

import dev.ward.analysis.domain.ir.SourceUnit;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds the files that a {@code #[cfg(test)] mod x;} declaration makes test code. */
final class RustTestModules {
  private static final Pattern MODULE =
      Pattern.compile(
          "((?:#\\[[^\\]]*\\]\\s*)*)(?:pub(?:\\([^)]*\\))?\\s+)?mod\\s+([A-Za-z_][A-Za-z_0-9]*)\\s*;"
      );
  private static final Pattern PATH_ATTRIBUTE = Pattern.compile(
      "#\\[path\\s*=\\s*\"([^\"]*)\"\\s*\\]"
  );
  private static final String CFG_TEST = "#[cfg(test)]";
  private static final Set<String> MODULE_ROOTS = Set.of("lib.rs", "main.rs", "mod.rs");

  private RustTestModules() {}

  /**
   * The paths of the files that a {@code #[cfg(test)] mod x;} declaration names, with the files
   * that those declare in turn. shortcut: the declarations are read from the text, so one inside a
   * comment or a string counts; upgrade when such a file is wrongly taken as test code.
   */
  static Set<String> files(final List<SourceUnit> units) {
    final Map<String, String> sources = new HashMap<>();
    units.forEach(unit -> sources.put(unit.path().replace('\\', '/'), unit.text()));
    final Set<String> files = new HashSet<>();
    final Deque<String> pending = new ArrayDeque<>();
    sources.forEach(
        (path, source) -> declared(path, source, true).stream()
            .filter(files::add)
            .forEach(pending::add)
    );
    while (!pending.isEmpty()) {
      final String path = pending.poll();
      declared(path, sources.getOrDefault(path, ""), false).stream()
          .filter(files::add)
          .forEach(pending::add);
    }
    return files;
  }

  /** The files that the {@code mod x;} declarations of {@code path} name, test ones only if asked. */
  private static List<String> declared(
      final String path,
      final String source,
      final boolean testOnly
  ) {
    final List<String> found = new ArrayList<>();
    final int slash = path.lastIndexOf('/');
    final String directory = slash < 0 ? "" : path.substring(0, slash + 1);
    final String name = path.substring(slash + 1);
    final String base =
        MODULE_ROOTS.contains(name)
            ? directory
            : directory + name.substring(0, name.length() - ".rs".length()) + "/";
    final Matcher module = MODULE.matcher(source);
    while (module.find()) {
      if (testOnly && !module.group(1).contains(CFG_TEST)) {
        continue;
      }
      final Matcher custom = PATH_ATTRIBUTE.matcher(module.group(1));
      if (custom.find()) {
        found.add(directory + custom.group(1));
      } else {
        found.add(base + module.group(2) + ".rs");
        found.add(base + module.group(2) + "/mod.rs");
      }
    }
    return found;
  }
}
