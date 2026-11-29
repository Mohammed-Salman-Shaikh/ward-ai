package dev.ward.analysis.domain.csharp;

import java.util.Map;
import java.util.Set;

/**
 * The analyzer ids that each C# rule stands for: the counterpart ids of the rule catalog in the
 * {@code dotnet-analyzers}, {@code dotnet-code-style} and {@code stylecop} tools. A {@code #pragma
 * warning disable} of one of these ids hides the rule. {@code CSharpAnalyzerIdsCatalogTest} fails
 * when this table differs from the catalog.
 */
public final class CSharpAnalyzerIds {
  private static final String PREFIX = "ward:csharp/";
  private static final Map<String, Set<String>> IDS =
      Map.ofEntries(
          Map.entry("anonymous-method-delegate", Set.of("SA1130")),
          Map.entry("attribute-list-split", Set.of("SA1133")),
          Map.entry("braces-required", Set.of("IDE0011", "SA1503")),
          Map.entry("const-field-name-pascal-case", Set.of("SA1303")),
          Map.entry("constant-on-left-of-comparison", Set.of("SA1131")),
          Map.entry("empty-single-line-comment", Set.of("SA1120")),
          Map.entry("field-name-camel-case", Set.of("SA1306")),
          Map.entry("field-not-private", Set.of("SA1401")),
          Map.entry("field-underscore-prefix", Set.of("SA1309")),
          Map.entry("file-scoped-namespace", Set.of("IDE0161")),
          Map.entry("general-exception-catch", Set.of("CA1031")),
          Map.entry("identifier-underscore", Set.of("CA1707")),
          Map.entry("interface-name-prefix", Set.of("CA1715", "SA1302")),
          Map.entry("local-name-camel-case", Set.of("SA1312")),
          Map.entry("method-complexity", Set.of("CA1502")),
          Map.entry("mutable-static-field-visible", Set.of("CA2211")),
          Map.entry("nullable-shorthand", Set.of("SA1125")),
          Map.entry("one-class-per-file", Set.of("SA1402")),
          Map.entry("one-namespace-per-file", Set.of("SA1403")),
          Map.entry("parameter-name-camel-case", Set.of("SA1313")),
          Map.entry("prefer-predefined-type", Set.of("SA1121")),
          Map.entry("region-directive", Set.of("SA1124")),
          Map.entry("reserved-exception-type", Set.of("CA2201")),
          Map.entry("single-line-comment-spacing", Set.of("SA1005")),
          Map.entry("string-empty-literal", Set.of("SA1122")),
          Map.entry("tls-verification-disabled", Set.of("CA5359")),
          Map.entry("type-name-pascal-case", Set.of("SA1300")),
          Map.entry("using-outside-namespace", Set.of("IDE0065", "SA1200")),
          Map.entry("visible-instance-field", Set.of("CA1051"))
      );

  private CSharpAnalyzerIds() {}

  /**
   * Returns the analyzer ids of a rule.
   *
   * @param ruleId the id of the Ward rule
   * @return its analyzer ids, empty for a rule that follows none
   */
  public static Set<String> forRule(final String ruleId) {
    return ruleId.startsWith(PREFIX)
        ? IDS.getOrDefault(ruleId.substring(PREFIX.length()), Set.of())
        : Set.of();
  }
}
