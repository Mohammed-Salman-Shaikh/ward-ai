package dev.ward.analysis.domain.node;

import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.port.ProjectContext;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The global names a Node project declares outside its source files: the ambient declarations of
 * its {@code .d.ts} files, the {@code globals} of its ESLint and Biome configs, and the globals of
 * a test framework that its configs name. Configs are read as text and never run, so a value that a
 * config computes, such as a spread of another object, is not seen. Declaring a global can only
 * remove a finding, never add one.
 *
 * <p>Shortcut: every name applies to the whole run, not to the folder of its config or of its
 * declaration file; upgrade when a project scopes globals by folder and a name from a sibling
 * folder hides a real finding.
 */
final class NodeProjectGlobals {
  private static final Pattern DECLARATION_FILE = Pattern.compile("\\.d\\.[cm]?ts$");
  private static final Pattern GLOBALS_KEY = Pattern.compile(
      "[\"']?globals[\"']?\\s*:\\s*([\\[{])"
  );
  private static final Pattern OBJECT_ENTRY =
      Pattern.compile("[\"']?([A-Za-z_$][\\w$]*)[\"']?\\s*:\\s*[\"']?(\\w+)[\"']?");
  private static final Pattern ARRAY_ENTRY = Pattern.compile("[\"']([A-Za-z_$][\\w$]*)[\"']");
  private static final Pattern TEST_ENV =
      Pattern.compile("[\"']?(jest|mocha|vitest|vitest/globals)[\"']?\\s*:\\s*true");
  private static final Pattern TSCONFIG_TYPES =
      Pattern.compile("[\"']types[\"']\\s*:\\s*\\[([^\\]]*)]");
  private static final Pattern TEST_TYPE = Pattern.compile(
      "[\"'](jest|mocha|vitest)(/globals)?[\"']"
  );
  private static final Pattern TEST_CONFIG =
      Pattern.compile(
          "(^|/)(jest\\.config\\.[^/]+|vitest\\.(config|workspace)\\.[^/]+|\\.mocharc[^/]*)$"
      );
  private static final Set<String> OFF = Set.of("off", "false");

  private NodeProjectGlobals() {}

  /** The names the project declares as globals, sorted. */
  static Set<String> of(final ProjectContext project) {
    final Set<String> names = new TreeSet<>();
    for (final SourceUnit unit : project.units()) {
      if (DECLARATION_FILE.matcher(unit.path()).find()) {
        names.addAll(NodeAmbientGlobals.ambient(project, unit));
      }
    }
    boolean testFramework = false;
    for (final Map.Entry<String, String> file : project.files().entrySet()) {
      names.addAll(configured(file.getValue()));
      testFramework |= TEST_CONFIG.matcher(file.getKey()).find() || namesTestFramework(file);
    }
    if (testFramework) {
      names.addAll(NodeTestGlobals.all());
    }
    return Set.copyOf(names);
  }

  private static boolean namesTestFramework(final Map.Entry<String, String> file) {
    final String text = file.getValue();
    return file.getKey().endsWith("tsconfig.json") || file.getKey().contains("tsconfig.")
        ? tsconfigTypes(text)
        : TEST_ENV.matcher(text).find();
  }

  private static boolean tsconfigTypes(final String text) {
    final Matcher types = TSCONFIG_TYPES.matcher(text);
    return types.find() && TEST_TYPE.matcher(types.group(1)).find();
  }

  /**
   * The names that the {@code globals} entries of a config text declare, as object keys or as the
   * strings of an array; an entry set to {@code off} or {@code false} is not declared.
   */
  static Set<String> configured(final String text) {
    final Set<String> names = new HashSet<>();
    final Matcher key = GLOBALS_KEY.matcher(text);
    while (key.find()) {
      final boolean array = "[".equals(key.group(1));
      final String block = block(text, key.end() - 1, array ? '[' : '{', array ? ']' : '}');
      final Matcher entry = (array ? ARRAY_ENTRY : OBJECT_ENTRY).matcher(block);
      while (entry.find()) {
        if (array || !OFF.contains(entry.group(2))) {
          names.add(entry.group(1));
        }
      }
    }
    return names;
  }

  /** The text between the bracket at {@code start} and its match, or to the end of the text. */
  private static String block(
      final String text,
      final int start,
      final char open,
      final char close
  ) {
    int depth = 0;
    for (int index = start; index < text.length(); index++) {
      final char current = text.charAt(index);
      if (current == open) {
        depth++;
      } else if (current == close) {
        depth--;
        if (depth == 0) {
          return text.substring(start + 1, index);
        }
      }
    }
    return text.substring(start + 1);
  }
}
