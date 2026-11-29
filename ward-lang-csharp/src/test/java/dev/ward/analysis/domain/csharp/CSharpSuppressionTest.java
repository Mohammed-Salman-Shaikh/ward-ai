package dev.ward.analysis.domain.csharp;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.ir.Span;
import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.port.FindingSuppression.Declared;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CSharpSuppressionTest {
  private static final String MARK = "int P;";
  private static final String SPLIT = "ward:csharp/attribute-list-split";
  private static final String FIELD = "ward:csharp/field-not-private";

  private static Declared read(final String source) {
    final Span whole = new Span(1, 1, 1, 1, 0, source.length());
    return new CSharpSuppression()
        .read(
            new SourceUnit("A.cs", AnalysisLanguage.CSHARP, source),
            new SyntaxNode("root", whole, Map.of(), List.of())
        );
  }

  /** Whether the finding on the last {@code int P;} of {@code source} is hidden. */
  private static boolean hides(final String source, final String ruleId) {
    final int start = source.lastIndexOf(MARK);
    return read(source).hides(ruleId, new Span(1, 1, 1, 1, start, start + MARK.length()));
  }

  @Test
  void aDisableOfTheMappedIdHidesTheRuleUntilItsRestore() {
    final String open = "#pragma warning disable SA1133\nint P;\n";
    final String closed = "#pragma warning disable SA1133\n#pragma warning restore SA1133\nint P;\n";

    assertThat(hides(open, SPLIT)).isTrue();
    assertThat(hides(closed, SPLIT)).isFalse();
  }

  @Test
  void noPragmaOrAnotherIdHidesNothing() {
    assertThat(hides("int P;\n", SPLIT)).isFalse();
    assertThat(hides("#pragma warning disable SA1401\nint P;\n", SPLIT)).isFalse();
    assertThat(hides("#pragma warning disable SA1133\nint P;\n", "ward:csharp/unmapped")).isFalse();
  }

  @Test
  void aListHidesEachIdWithItsOwnRegionAndIgnoresComments() {
    final String list = "#pragma warning disable CS1591, SA1401 // reason\nint P;\n";
    final String partial =
        "#pragma warning disable SA1133, SA1401\n#pragma warning restore SA1133\nint P;\n";

    assertThat(hides(list, FIELD)).isTrue();
    assertThat(hides(partial, SPLIT)).isFalse();
    assertThat(hides(partial, FIELD)).isTrue();
  }

  @Test
  void aDisableWithoutIdsHidesEveryRuleAndARestoreWithoutIdsEndsIt() {
    final String all = "#pragma warning disable\nint P;\n";
    final String ended = "#pragma warning disable\n#pragma warning restore\nint P;\n";
    final String single = "#pragma warning disable\n#pragma warning restore SA1133\nint P;\n";

    assertThat(hides(all, SPLIT)).isTrue();
    assertThat(hides(all, FIELD)).isTrue();
    assertThat(hides(ended, SPLIT)).isFalse();
    assertThat(hides(single, SPLIT)).isFalse();
    assertThat(hides(single, FIELD)).isTrue();
  }

  @Test
  void aFindingBeforeThePragmaIsKeptAndSpacesAroundTheHashAreAllowed() {
    final String before = "int P;\n#pragma warning disable SA1133\nint Q;\n";
    final String spaced = "  #  pragma   warning  disable  SA1133\nint P;\n";

    assertThat(read(before).hides(SPLIT, new Span(1, 1, 1, 1, 0, MARK.length()))).isFalse();
    assertThat(hides(spaced, SPLIT)).isTrue();
  }
}
