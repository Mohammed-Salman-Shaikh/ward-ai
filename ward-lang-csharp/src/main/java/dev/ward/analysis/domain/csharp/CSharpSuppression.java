package dev.ward.analysis.domain.csharp;

import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.ir.Span;
import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.port.FindingSuppression;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Drops the findings that a {@code #pragma warning disable} of the user hides, as the C# compiler
 * does. A rule is hidden from the pragma to the {@code restore} of the same id, or to the end of
 * the file, when the pragma names one of the analyzer ids the rule stands for (see {@link
 * CSharpAnalyzerIds}). A pragma without an id list disables, and a restore without one restores,
 * every warning; a restore of one id ends the region of that id only.
 */
public final class CSharpSuppression implements FindingSuppression {
  private static final Pattern PRAGMA =
      Pattern.compile(
          "^[ \\t]*#[ \\t]*pragma[ \\t]+warning[ \\t]+(disable|restore)\\b([^\\r\\n]*)",
          Pattern.MULTILINE
      );
  private static final Pattern COMMENT = Pattern.compile("//.*|/\\*.*?\\*/");

  /** One pragma: where it starts, whether it disables, and its ids (empty means all warnings). */
  private record Event(int offset, boolean disable, Set<String> ids) {}

  @Override
  public Declared read(final SourceUnit unit, final SyntaxNode tree) {
    final List<Event> events = events(unit.text());
    return (ruleId, span) -> span != null && hides(events, ruleId, span);
  }

  private static List<Event> events(final String text) {
    final List<Event> events = new ArrayList<>();
    final Matcher matcher = PRAGMA.matcher(text);
    while (matcher.find()) {
      events.add(
          new Event(matcher.start(), "disable".equals(matcher.group(1)), ids(matcher.group(2)))
      );
    }
    return events;
  }

  private static Set<String> ids(final String list) {
    return Arrays.stream(COMMENT.matcher(list).replaceAll("").split(","))
        .map(String::trim)
        .filter(id -> !id.isEmpty())
        .collect(Collectors.toSet());
  }

  private static boolean hides(final List<Event> events, final String ruleId, final Span span) {
    final Set<String> mapped = CSharpAnalyzerIds.forRule(ruleId);
    if (mapped.isEmpty()) {
      return false;
    }
    boolean all = false;
    final Map<String, Boolean> own = new HashMap<>();
    for (final Event event : events) {
      if (event.offset() > span.startOffset()) {
        break;
      }
      if (event.ids().isEmpty()) {
        all = event.disable();
        own.clear();
      } else {
        event.ids().forEach(id -> own.put(id, event.disable()));
      }
    }
    final boolean everything = all;
    return mapped.stream().anyMatch(id -> own.getOrDefault(id, everything));
  }
}
