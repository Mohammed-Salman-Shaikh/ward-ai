package dev.ward.analysis.domain.rule.check;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tells from a file path whether a Kotlin file belongs to a source set that can see Java. In a
 * multiplatform project the source sets are the folders {@code src/<target>Main} and {@code
 * src/<target>Test}: only {@code jvm}, {@code android} and {@code desktop} targets run on the JVM,
 * so any other one ({@code common}, {@code native}, {@code js}, {@code ios}, {@code wasmJs}, ...)
 * has no Java interop and no platform type. A path with no such folder, such as {@code
 * src/main/kotlin}, is a plain JVM project. A JVM target with another custom name is read as
 * non-JVM, which only makes a rule quieter.
 */
final class KotlinSourceSets {
  private static final String SOURCE_ROOT = "src";
  private static final Pattern TARGET_SOURCE_SET = Pattern.compile("(.+)(?:Main|Test)");
  private static final List<String> JVM_TARGETS = List.of("jvm", "android", "desktop");

  private KotlinSourceSets() {}

  /** Returns whether a file at {@code path} may use Java types; an unknown path may. */
  static boolean mayUseJava(final String path) {
    if (path == null) {
      return true;
    }
    final String[] segments = path.replace('\\', '/').split("/");
    for (int index = 1; index < segments.length; index++) {
      final Matcher set = TARGET_SOURCE_SET.matcher(segments[index]);
      if (SOURCE_ROOT.equals(segments[index - 1]) && set.matches()) {
        return JVM_TARGETS.stream().anyMatch(target -> set.group(1).startsWith(target));
      }
    }
    return true;
  }
}
