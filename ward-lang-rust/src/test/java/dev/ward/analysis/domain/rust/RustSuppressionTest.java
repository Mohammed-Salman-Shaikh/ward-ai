package dev.ward.analysis.domain.rust;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.ir.Span;
import dev.ward.analysis.domain.port.FindingSuppression.Declared;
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

  private static boolean hides(final String path, final String source, final String ruleId) {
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
  void aCfgAllThatRequiresTestIsTestCodeAndACfgAnyIsNot() {
    final String all = "#[cfg(all(test, not(loom)))]\nmod t { fn f() { x.unwrap(); } }\n";
    final String last = "#[cfg(all(not(loom), test))]\nmod t { fn f() { x.unwrap(); } }\n";
    final String any = "#[cfg(any(test, loom))]\nmod t { fn f() { x.unwrap(); } }\n";
    final String nested = "#[cfg(all(not(test), loom))]\nmod t { fn f() { x.unwrap(); } }\n";

    assertThat(hides(LIB, all, UNWRAP)).isTrue();
    assertThat(hides(LIB, last, UNWRAP)).isTrue();
    assertThat(hides(LIB, any, UNWRAP)).isFalse();
    assertThat(hides(LIB, nested, UNWRAP)).isFalse();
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

  @Test
  void testCodeIsExemptFromTheRulesThatPanicOrPrintOnPurpose() {
    final String module = "#[cfg(test)]\nmod t { fn f() { x.unwrap(); } }\n";
    final String function = "#[test]\nfn f() { x.unwrap(); }\n";
    final String library = "fn f() { x.unwrap(); }\n";

    assertThat(hides(LIB, module, UNWRAP)).isTrue();
    assertThat(hides(LIB, function, "ward:rust/panic")).isTrue();
    assertThat(hides("tests/api.rs", library, UNWRAP)).isTrue();
    assertThat(hides("src/fs/file/tests.rs", library, UNWRAP)).isTrue();
    assertThat(hides("src/fs/file/contests.rs", library, UNWRAP)).isFalse();
    assertThat(hides(LIB, library, UNWRAP)).isFalse();
  }

  @Test
  void testCodeIsNotExemptFromOtherRules() {
    final String module = "#[cfg(test)]\nmod t { fn f() { x.unwrap(); } }\n";

    assertThat(hides(LIB, module, "ward:rust/too-many-arguments")).isFalse();
    assertThat(hides("tests/api.rs", module, "ward:rust/todo")).isFalse();
  }

  @Test
  void aCfgThatIsNotTestIsNotTestCode() {
    final String source = "#[cfg(not(test))]\nfn f() { x.unwrap(); }\n";

    assertThat(hides(LIB, source, UNWRAP)).isFalse();
  }
}
