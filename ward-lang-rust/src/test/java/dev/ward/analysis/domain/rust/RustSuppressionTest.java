package dev.ward.analysis.domain.rust;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.ir.AnalysisFinding;
import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.ir.AnalysisSeverity;
import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.ir.Span;
import dev.ward.analysis.domain.port.FindingSuppression.Declared;
import java.util.List;
import org.junit.jupiter.api.Test;

class RustSuppressionTest {
  private static final String CALL = "x.unwrap()";
  private static final String LIB = "src/lib.rs";
  private static final String UNWRAP = "ward:rust/unwrap-used";

  private static Declared read(final String path, final String source) {
    final SourceUnit unit = new SourceUnit(path, AnalysisLanguage.RUST, source);
    return new RustSuppression().read(unit, RustScopeFixtures.tree(source));
  }

  /** The span of the first call in {@code source}. */
  private static Span at(final String source) {
    final int start = source.indexOf(CALL);
    return new Span(1, 1, 1, 1, start, start + CALL.length());
  }

  static boolean hides(final String path, final String source, final String ruleId) {
    return read(path, source).hides(ruleId, at(source));
  }

  @Test
  void anAllowOrExpectOfTheMappedLintHidesTheRuleOnTheItem() {
    final String allow = "#[allow(clippy::unwrap_used)]\nfn f() { x.unwrap(); }\n";
    final String expect =
        "#[expect(clippy::unwrap_used, reason = \"ok\")]\nfn f() { x.unwrap(); }\n";

    assertThat(hides(LIB, allow, UNWRAP)).isTrue();
    assertThat(hides(LIB, expect, UNWRAP)).isTrue();
  }

  @Test
  void anotherLintOrAnotherItemIsNotHidden() {
    final String other = "#[allow(clippy::panic)]\nfn f() { x.unwrap(); }\n";
    final String sibling = "#[allow(clippy::unwrap_used)]\nfn f() {}\nfn g() { x.unwrap(); }\n";
    final String warn = "#[warn(clippy::unwrap_used)]\nfn f() { x.unwrap(); }\n";

    assertThat(hides(LIB, other, UNWRAP)).isFalse();
    assertThat(hides(LIB, sibling, UNWRAP)).isFalse();
    assertThat(hides(LIB, warn, UNWRAP)).isFalse();
  }

  @Test
  void anInnerAttributeCoversTheWholeFileAndAnImplCoversItsMethods() {
    final String crate = "#![allow(clippy::unwrap_used)]\nfn f() { x.unwrap(); }\n";
    final String owner = "#[allow(clippy::unwrap_used)]\nimpl S { fn f() { x.unwrap(); } }\n";

    assertThat(hides(LIB, crate, UNWRAP)).isTrue();
    assertThat(hides(LIB, owner, UNWRAP)).isTrue();
  }

  @Test
  void aLintListHidesEveryNamedRule() {
    final String source =
        "#[allow(clippy::unwrap_used, clippy::expect_used)]\nfn f() { x.unwrap(); }\n";

    assertThat(hides(LIB, source, "ward:rust/expect-used")).isTrue();
    assertThat(hides(LIB, source, "ward:rust/panic")).isFalse();
  }

  private static SourceUnit unit(final String path, final String source) {
    return new SourceUnit(path, AnalysisLanguage.RUST, source);
  }

  private static boolean hiddenIn(final String file, final SourceUnit... units) {
    final AnalysisFinding finding =
        new AnalysisFinding(
            "ward:rust/wildcard-imports",
            AnalysisSeverity.WARNING,
            "glob",
            file,
            1,
            1,
            null,
            List.of(),
            null,
            List.of()
        );
    return new RustSuppression().project(List.of(units)).test(finding);
  }

  @Test
  void aFileDeclaredAsACfgTestModuleInItsParentIsTestCode() {
    final SourceUnit lib = unit("src/lib.rs", "#[cfg(test)]\nmod mocks;\n");
    final SourceUnit mocks = unit("src/mocks.rs", "use super::*;\n");

    assertThat(hiddenIn("src/mocks.rs", lib, mocks)).isTrue();
  }

  @Test
  void aModuleDeclaredWithoutCfgTestIsNotTestCode() {
    final SourceUnit lib = unit("src/lib.rs", "mod mocks;\n");
    final SourceUnit mocks = unit("src/mocks.rs", "use super::*;\n");

    assertThat(hiddenIn("src/mocks.rs", lib, mocks)).isFalse();
  }

  @Test
  void thePathAttributeAndNestedDirectoriesNameTheTestFile() {
    final SourceUnit parent =
        unit(
            "src/x.rs",
            "#[cfg(test)]\n#[path = \"x_tests.rs\"]\nmod tests;\n#[cfg(test)]\nmod y;\n"
        );

    assertThat(hiddenIn("src/x_tests.rs", parent)).isTrue();
    assertThat(hiddenIn("src/x/y.rs", parent)).isTrue();
    assertThat(hiddenIn("src/x/y/mod.rs", parent)).isTrue();
    assertThat(hiddenIn("src/other.rs", parent)).isFalse();
  }

  @Test
  void aTestFileDeclaresItsOwnModulesAsTestCode() {
    final SourceUnit lib = unit("src/lib.rs", "#[cfg(test)]\nmod mocks;\n");
    final SourceUnit mocks = unit("src/mocks.rs", "mod inner;\n");

    assertThat(hiddenIn("src/mocks/inner.rs", lib, mocks)).isTrue();
  }

  @Test
  void onlyTheRulesThatTestCodeMayBreakAreHidden() {
    final SourceUnit lib = unit("src/lib.rs", "#[cfg(test)]\nmod mocks;\n");
    final AnalysisFinding other =
        new AnalysisFinding(
            "ward:rust/too-many-arguments",
            AnalysisSeverity.WARNING,
            "m",
            "src/mocks.rs",
            1,
            1,
            null,
            List.of(),
            null,
            List.of()
        );

    assertThat(new RustSuppression().project(List.of(lib)).test(other)).isFalse();
  }
}
