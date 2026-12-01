package dev.ward.analysis.domain.python;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Reads the classes of a project that one project scan found: by the dotted name through which a
 * file imports the class, such as {@code app.errors.NotFound}, the dotted names of its bases. A base
 * is the dotted name of a class of the project, or of a library, when the file imports it, and the
 * name as written otherwise, such as {@code Exception}. A name through which a class is only
 * re-exported, as a package's {@code __init__.py} does, has one base that starts with {@value
 * #ALIAS} and names the class it stands for.
 */
public final class PythonProjectClasses {
  private static final String ALIAS = "=";
  private static final String NEXT = ",";
  private static final String ENTRY = "=";
  private static final String LINE = "\n";

  private PythonProjectClasses() {}

  /**
   * The class that {@code id} names, following the re-exports of the project; {@code id} itself
   * when it is no re-export.
   *
   * @param classes the classes of the project, by dotted name
   * @param id a dotted name
   * @return the dotted name of the class
   */
  public static String canonical(final Map<String, List<String>> classes, final String id) {
    String current = id;
    for (int step = 0; step <= classes.size(); step++) {
      final String target = aliasTarget(classes.get(current));
      if (target.isEmpty()) {
        return current;
      }
      current = target;
    }
    return current;
  }

  /**
   * The bases of the class that {@code id} names, following a re-export; empty for a name the
   * project does not declare.
   *
   * @param classes the classes of the project, by dotted name
   * @param id a dotted name
   * @return the bases, by dotted name
   */
  public static List<String> basesOf(final Map<String, List<String>> classes, final String id) {
    return classes.getOrDefault(canonical(classes, id), List.of());
  }

  /**
   * Whether the project declares or re-exports the class {@code id}.
   *
   * @param classes the classes of the project, by dotted name
   * @param id a dotted name
   * @return whether {@code id} is known
   */
  public static boolean declares(final Map<String, List<String>> classes, final String id) {
    return classes.containsKey(id);
  }

  /**
   * The dotted name that {@code name}, written in a file with these imports, stands for.
   *
   * @param name a name as written, possibly dotted
   * @param imports what the names bound by the imports of the file stand for
   * @return the dotted name, empty when the name is not imported
   */
  public static Optional<String> qualify(final String name, final Map<String, String> imports) {
    return PythonNoReturnCalls.resolve(name, imports);
  }

  /** The dotted names of the classes that derive from one of {@code roots}, directly or not. */
  static Set<String> derivedFrom(final Map<String, List<String>> classes, final Set<String> roots) {
    final Set<String> derived = new HashSet<>();
    boolean grew = true;
    while (grew) {
      final int before = derived.size();
      classes.forEach(
          (id, bases) -> {
            if (bases.stream().map(PythonProjectClasses::target).anyMatch(
                base -> roots.contains(base) || derived.contains(base)
            )) {
              derived.add(id);
            }
          }
      );
      grew = derived.size() > before;
    }
    return derived;
  }

  /** A value that changes when a class, a base or a re-export of the project changes. */
  static String digest(final Map<String, List<String>> classes) {
    return new TreeMap<>(classes).entrySet().stream()
        .map(entry -> entry.getKey() + ENTRY + String.join(NEXT, entry.getValue()))
        .collect(Collectors.joining(LINE));
  }

  /** The base list of a name that is only a re-export of {@code target}. */
  static List<String> alias(final String target) {
    return List.of(ALIAS + target);
  }

  private static String target(final String base) {
    return base.startsWith(ALIAS) ? base.substring(ALIAS.length()) : base;
  }

  private static String aliasTarget(final List<String> bases) {
    return bases != null && bases.size() == 1 && bases.get(0).startsWith(ALIAS)
        ? bases.get(0).substring(ALIAS.length())
        : "";
  }
}
