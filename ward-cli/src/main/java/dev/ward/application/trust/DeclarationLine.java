package dev.ward.application.trust;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Finds the line of a manifest that names a package. It reads text, not the manifest's grammar: the
 * first line with the quoted name (a JSON manifest), else the first line with the name as a whole
 * word once separators are normalized as PEP 503 does (a Python manifest).
 */
final class DeclarationLine {
  private DeclarationLine() {}

  /** Returns the 1-based line of the first mention of {@code name} in {@code text}. */
  static Optional<Integer> of(final Optional<String> text, final String name) {
    if (text.isEmpty()) {
      return Optional.empty();
    }
    final List<String> lines = text.get().lines().toList();
    final String quoted = "\"" + name + "\"";
    for (int i = 0; i < lines.size(); i++) {
      if (lines.get(i).contains(quoted)) {
        return Optional.of(i + 1);
      }
    }
    final Pattern word =
        Pattern.compile("(?<![a-z0-9-])" + Pattern.quote(normalize(name)) + "(?![a-z0-9-])");
    for (int i = 0; i < lines.size(); i++) {
      if (word.matcher(normalize(lines.get(i))).find()) {
        return Optional.of(i + 1);
      }
    }
    return Optional.empty();
  }

  private static String normalize(final String text) {
    return text.toLowerCase(Locale.ROOT).replace('_', '-').replace('.', '-');
  }
}
