package dev.ward.analysis.domain.rust;

import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.ir.Span;
import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.port.FindingSuppression;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Drops the findings that Rust source declares acceptable. An {@code allow} or {@code expect}
 * attribute names a lint, and it hides the findings of the Ward rule with that name (the lint's
 * last path segment, with {@code _} for {@code -}) on the item that carries it, or on the whole
 * module or file for an inner attribute. Test code ({@code #[cfg(test)]} items, {@code #[test]}
 * functions and files under a {@code tests} directory) is exempt from the rules that panic, print
 * index or glob-import on purpose there.
 */
public final class RustSuppression implements FindingSuppression {
  private static final Pattern STRING = Pattern.compile("\"(?:\\\\.|[^\"\\\\])*\"");
  private static final Pattern LEVEL = Pattern.compile("#!?\\[(?:allow|expect)\\((.*)\\)\\]");
  private static final Pattern TEST_ATTRIBUTE =
      Pattern.compile("#\\[(?:cfg\\(test\\)|(?:[A-Za-z_][A-Za-z_0-9]*::)*test(?:\\(.*\\))?)\\]");
  private static final String TESTS_DIRECTORY = "tests";
  private static final Set<String> TEST_EXEMPT =
      Set.of(
          "unwrap_used",
          "expect_used",
          "panic",
          "dbg_macro",
          "print_stdout",
          "print_stderr",
          "indexing_slicing",
          "wildcard_imports"
      );

  /** The region that one attribute list covers, with the lints it allows and whether it is test. */
  private record Region(int start, int end, Set<String> lints, boolean test) {}

  @Override
  public Declared read(final SourceUnit unit, final SyntaxNode tree) {
    final List<Region> regions = new ArrayList<>();
    collect(tree, regions);
    final boolean testFile = Arrays.asList(unit.path().split("[/\\\\]")).contains(TESTS_DIRECTORY);
    return (ruleId, span) -> span != null && hides(regions, testFile, ruleId, span);
  }

  private static boolean hides(
      final List<Region> regions,
      final boolean testFile,
      final String ruleId,
      final Span span
  ) {
    final String lint = ruleId.substring(ruleId.lastIndexOf('/') + 1).replace('-', '_');
    final boolean exempt = TEST_EXEMPT.contains(lint);
    return exempt && testFile
        || regions.stream()
            .filter(region -> covers(region, span))
            .anyMatch(region -> region.lints().contains(lint) || exempt && region.test());
  }

  private static boolean covers(final Region region, final Span span) {
    return region.start() <= span.startOffset() && span.endOffset() <= region.end();
  }

  private static boolean isAttribute(final SyntaxNode node) {
    return "outerAttribute".equals(node.kind()) || "innerAttribute".equals(node.kind());
  }

  private static void collect(final SyntaxNode node, final List<Region> regions) {
    final List<String> attributes =
        node.children().stream().filter(RustSuppression::isAttribute).map(RustTrees::text).toList();
    if (!attributes.isEmpty()) {
      regions.add(region(node.span(), attributes));
    }
    node.children().forEach(child -> collect(child, regions));
  }

  private static Region region(final Span span, final List<String> attributes) {
    final Set<String> lints = new HashSet<>();
    boolean test = false;
    for (final String attribute : attributes) {
      lints.addAll(lints(attribute));
      test |= TEST_ATTRIBUTE.matcher(attribute).matches();
    }
    return new Region(span.startOffset(), span.endOffset(), lints, test);
  }

  /** The last path segments of the lints that {@code attribute} allows or expects, if it does. */
  private static Set<String> lints(final String attribute) {
    final Matcher level = LEVEL.matcher(STRING.matcher(attribute).replaceAll("\"\""));
    if (!level.matches()) {
      return Set.of();
    }
    return Arrays.stream(level.group(1).split(","))
        .filter(entry -> !entry.contains("="))
        .map(entry -> entry.substring(entry.lastIndexOf(':') + 1).trim().toLowerCase(Locale.ROOT))
        .filter(name -> !name.isEmpty())
        .collect(Collectors.toSet());
  }
}
