package dev.ward.analysis.domain.rust;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.rule.check.RuleCheck;
import java.util.List;
import org.junit.jupiter.api.Test;

class RustTypedStyleChecksTest {
  private static final String ISSUE =
      "fn width(s: &str) -> usize { s.len() }\n"
          + "fn demo(v: &[&str], it: impl ExactSizeIterator<Item = u8>) -> bool {\n"
          + "  let _ = v.iter().map(|s| width(s)).max();\n"
          + "  it.len() > 0\n}\n";

  private static int count(final RuleCheck check, final String source) {
    return check.matches(RustScopeFixtures.tree(source)).size();
  }

  @Test
  void theIssueSnippetWithUnknownTypesReportsNothing() {
    assertThat(count(new RustRedundantClosureCheck("m"), ISSUE)).isZero();
    assertThat(count(new RustLenZeroCheck("m"), ISSUE)).isZero();
  }

  @Test
  void aLenComparedWithZeroOnAVecIsReported() {
    final String source = "fn f() -> bool { let v: Vec<i32> = vec![]; v.len() == 0 }";

    assertThat(count(new RustLenZeroCheck("m"), source)).isEqualTo(1);
  }

  @Test
  void aLenInsideIsEmptyIsLeftAlone() {
    final String source = "impl Bag { fn is_empty(&self) -> bool { self.0.len() == 0 } }\n"
        + "struct Bag(Vec<u8>);";

    assertThat(count(new RustLenZeroCheck("m"), source)).isZero();
  }

  @Test
  void aClosureOverAnI32ItemCallingAnI32FunctionIsReported() {
    final String source = "fn f(x: i32) -> i32 { x }\n"
        + "fn g(v: Vec<i32>) { v.into_iter().map(|x| f(x)); v.iter().map(|x: i32| f(x)); }";

    assertThat(count(new RustRedundantClosureCheck("m"), source)).isEqualTo(2);
  }

  @Test
  void aFunctionDeclaredTwiceOrAMethodIsNotACallee() {
    final String twice = "fn f(x: i32) {} mod m { fn f(x: u8) {} }\n"
        + "fn g(v: Vec<i32>) { v.into_iter().map(|x| f(x)); }";
    final String method = "impl A { fn f(x: i32) {} }\n"
        + "fn g(v: Vec<i32>) { v.into_iter().map(|x| f(x)); }";

    assertThat(count(new RustRedundantClosureCheck("m"), twice)).isZero();
    assertThat(count(new RustRedundantClosureCheck("m"), method)).isZero();
  }

  @Test
  void aCloneOfAnOwnedOrGenericItemIsNotAMapClone() {
    final List<String> quiet =
        List.of(
            "fn f(v: Vec<String>) { v.into_iter().map(|s| s.clone()); }",
            "fn f<T>(v: &[T]) { v.iter().map(|x| x.clone()); }",
            "fn f(v: Vec<&str>) { v.iter().map(|x| x.clone()); }",
            "fn f(v: X) { v.iter().map(|x| x.clone()); }"
        );

    quiet.forEach(source -> assertThat(count(new RustMapCloneCheck("m"), source)).isZero());
    assertThat(
        count(new RustMapCloneCheck("m"), "fn f(v: &[String]) { v.iter().map(|s| s.clone()); }")
    )
        .isEqualTo(1);
  }
}
