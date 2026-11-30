package dev.ward.infrastructure.rule.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.csharp.CSharpAnalyzerIds;
import dev.ward.analysis.domain.ir.AnalysisLanguage;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The analyzer ids that C# pragmas hide must be the counterpart ids of the catalog. */
class CSharpAnalyzerIdsCatalogTest {
  private static final List<String> TOOLS =
      List.of("dotnet-analyzers", "dotnet-code-style", "stylecop");

  @Test
  void everyImplementedCSharpRowHasExactlyItsCatalogCounterpartIds() {
    int mapped = 0;
    for (final CatalogRow row : new RuleCatalogReader().load().rows()) {
      if (row.status(AnalysisLanguage.CSHARP).status() != CatalogStatus.IMPLEMENTED) {
        continue;
      }
      final Set<String> expected = counterpartIds(row);
      final String id = row.idFor(AnalysisLanguage.CSHARP);
      assertThat(CSharpAnalyzerIds.forRule(id)).as(id).isEqualTo(expected);
      mapped += expected.isEmpty() ? 0 : 1;
    }
    assertThat(mapped).isPositive();
  }

  private static Set<String> counterpartIds(final CatalogRow row) {
    final Set<String> ids = new HashSet<>();
    TOOLS.forEach(tool -> ids.addAll(row.counterparts().getOrDefault(tool, List.of())));
    return ids;
  }
}
