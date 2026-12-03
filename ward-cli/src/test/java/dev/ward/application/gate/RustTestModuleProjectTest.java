package dev.ward.application.gate;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.application.rule.FrontendSupport;
import dev.ward.analysis.application.rule.RuleEngine;
import dev.ward.analysis.domain.ir.AnalysisFinding;
import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.port.AnalysisCache;
import dev.ward.analysis.domain.rule.RuleDefinition;
import dev.ward.analysis.frontend.antlr.AntlrLanguageFrontend;
import dev.ward.infrastructure.analysis.GateFrontends;
import dev.ward.infrastructure.rule.BundledRuleMatchers;
import dev.ward.infrastructure.rule.ClasspathRuleSource;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class RustTestModuleProjectTest {
  private static final String WILDCARD = "ward:rust/wildcard-imports";
  private static final String LIB = "src/lib.rs";
  private static final String MOCKS = "src/mocks.rs";
  private static final String GLOB = "use super::*;\n";
  private static final String TEST_MOD = "#[cfg(test)]\nmod mocks;\n";

  private final List<FrontendSupport> frontends =
      GateFrontends.create(new AntlrLanguageFrontend());
  private final RuleDefinition rule =
      new ClasspathRuleSource().load().rules().stream()
          .filter(definition -> WILDCARD.equals(definition.id()))
          .findFirst()
          .orElseThrow();

  private static SourceUnit rust(final String path, final String text) {
    return new SourceUnit(path, AnalysisLanguage.RUST, text);
  }

  private List<AnalysisFinding> engine(final SourceUnit... units) {
    return new RuleEngine(BundledRuleMatchers.create())
        .run(List.of(units), frontends, List.of(rule))
        .findings();
  }

  @Test
  void aCfgTestModuleDeclaredInTheParentIsNotReported() {
    assertThat(engine(rust(LIB, TEST_MOD), rust(MOCKS, GLOB))).isEmpty();
  }

  @Test
  void aModuleWithoutCfgTestIsReportedOnce() {
    final List<AnalysisFinding> findings = engine(rust(LIB, "mod mocks;\n"), rust(MOCKS, GLOB));

    assertThat(findings).hasSize(1);
    assertThat(findings.get(0).file()).isEqualTo(MOCKS);
  }

  @Test
  void aCfgTestModuleWithAPathAttributeNamesItsFile() {
    final SourceUnit parent =
        rust("src/x.rs", "#[cfg(test)]\n#[path = \"x_tests.rs\"]\nmod tests;\n");

    assertThat(engine(parent, rust("src/x_tests.rs", GLOB))).isEmpty();
  }

  @Test
  void aCachedParentStillHidesTheFindingOfAReanalysedChild() {
    final Map<String, String> entries = new HashMap<>();
    final AnalysisCache cache =
        new AnalysisCache() {
          @Override
          public Optional<String> read(final String key) {
            return Optional.ofNullable(entries.get(key));
          }

          @Override
          public void write(final String key, final String value) {
            entries.put(key, value);
          }
        };
    final UnitResultCache results =
        new UnitResultCache(
            new RuleEngine(BundledRuleMatchers.create()),
            AnalysisCacheFixtures.codec(),
            "0.6.0",
            List.of()
        );
    final SourceUnit lib = rust(LIB, TEST_MOD);
    // The first run caches both files; mocks.rs is then edited, so it alone is a miss.
    results.run(cache, List.of(lib, rust(MOCKS, "fn f() {}\n")), frontends, List.of(rule));

    final List<AnalysisFinding> hidden =
        results.run(cache, List.of(lib, rust(MOCKS, GLOB)), frontends, List.of(rule)).findings();
    // The parent loses #[cfg(test)] and is a miss; the child is a hit, and the finding appears.
    final List<AnalysisFinding> shown =
        results.run(
            cache,
            List.of(rust(LIB, "mod mocks;\n"), rust(MOCKS, GLOB)),
            frontends,
            List.of(rule)
        )
            .findings();
    final List<AnalysisFinding> hiddenAgain =
        results.run(cache, List.of(lib, rust(MOCKS, GLOB)), frontends, List.of(rule)).findings();

    assertThat(hidden).isEmpty();
    assertThat(shown).hasSize(1);
    assertThat(hiddenAgain).isEmpty();
  }
}
