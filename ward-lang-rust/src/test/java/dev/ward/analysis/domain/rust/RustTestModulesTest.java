package dev.ward.analysis.domain.rust;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.ir.AnalysisFinding;
import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.ir.AnalysisSeverity;
import dev.ward.analysis.domain.ir.SourceUnit;
import java.util.List;
import org.junit.jupiter.api.Test;

class RustTestModulesTest {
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
