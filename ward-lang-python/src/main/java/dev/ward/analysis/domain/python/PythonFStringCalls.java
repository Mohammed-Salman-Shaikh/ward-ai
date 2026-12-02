package dev.ward.analysis.domain.python;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds the calls in the replacement fields of an f-string token, with their arguments. */
final class PythonFStringCalls {
  private static final Pattern ATTRIBUTE = Pattern.compile("\\.[A-Za-z_][A-Za-z0-9_]*");

  private PythonFStringCalls() {}

  /**
   * The calls the replacement fields of the f-string token make: a name, attributes and an opening
   * parenthesis, such as {@code hashlib.md5(}.
   */
  static List<PythonFStrings.Call> calls(final String token) {
    final List<PythonFStrings.Call> calls = new ArrayList<>();
    for (final PythonFStrings.Use use : PythonFStrings.names(token)) {
      int end = use.to();
      Matcher attribute = ATTRIBUTE.matcher(token).region(end, token.length());
      while (attribute.lookingAt()) {
        end = attribute.end();
        attribute = ATTRIBUTE.matcher(token).region(end, token.length());
      }
      if (end < token.length() && token.charAt(end) == '(') {
        calls.add(
            new PythonFStrings.Call(
                token.substring(use.from(), end),
                use.from(),
                end,
                arguments(token, end)
            )
        );
      }
    }
    return calls;
  }

  /**
   * The arguments of the call whose opening parenthesis is at {@code open}: the text between
   * top-level commas up to the matching parenthesis, as ranges of the token text.
   */
  private static List<PythonFStrings.Range> arguments(final String token, final int open) {
    final List<PythonFStrings.Range> found = new ArrayList<>();
    int depth = 0;
    int from = open + 1;
    int index = open;
    while (index < token.length()) {
      final char current = token.charAt(index);
      if (PythonFStrings.isQuote(current)) {
        index = PythonFStrings.skipString(token, index);
        continue;
      }
      depth += "([{".indexOf(current) >= 0 ? 1 : 0;
      depth -= ")]}".indexOf(current) >= 0 ? 1 : 0;
      if (depth == 0 || depth == 1 && current == ',') {
        addArgument(token, from, index, found);
        from = index + 1;
      }
      if (depth == 0) {
        return found;
      }
      index++;
    }
    return List.of();
  }

  private static void addArgument(
      final String token,
      final int from,
      final int to,
      final List<PythonFStrings.Range> found
  ) {
    if (!token.substring(from, to).isBlank()) {
      found.add(new PythonFStrings.Range(from, to));
    }
  }
}
