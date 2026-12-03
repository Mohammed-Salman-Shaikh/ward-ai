package dev.ward.analysis.domain.python;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.frontend.antlr.AntlrLanguageFrontend;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** A dict of quoted values stays quoted while it only grows by safe subscript assignments. */
class PythonQuotedDictsTest {
  private static final String HEAD =
      "def f(connection, name, other, k, fill, flag):\n"
          + "    o = {'a': connection.ops.quote_name(name)}\n";

  private static boolean quoted(final String body) {
    final SourceUnit unit = new SourceUnit("m.py", AnalysisLanguage.PYTHON, HEAD + body);
    final SyntaxNode tree = new AntlrLanguageFrontend().parse(unit).tree();
    final SyntaxNode function = PythonSyntax.firstOfKind(tree, "funcdef").orElseThrow();
    return PythonSanitizedLocals.of(function, Map.of(), Map.of(), false).containsKey("o");
  }

  @Test
  void aDictThatIsNeverChangedIsQuoted() {
    assertThat(quoted("    x = 1\n")).isTrue();
  }

  @Test
  void literalKeysWithFixedOrQuotedValuesKeepItQuoted() {
    assertThat(quoted("    o['b'] = 'true'\n")).isTrue();
    assertThat(
        quoted("    if flag:\n        o['b'] = connection.ops.quote_name(other)\n")
    ).isTrue();
    assertThat(quoted("    o['b'] = 'x'\n    o['c'] = 'y'\n")).isTrue();
  }

  @Test
  void aRawValueOrANonLiteralKeyDropsIt() {
    assertThat(quoted("    o['b'] = other\n")).isFalse();
    assertThat(quoted("    o[k] = 'x'\n")).isFalse();
    assertThat(quoted("    o['b'] = connection.ops.quote_name(other) + other\n")).isFalse();
    assertThat(quoted("    o['b'] = 'x'\n    o[k] = 'y'\n")).isFalse();
  }

  @Test
  void anyOtherChangeDropsIt() {
    assertThat(quoted("    o.update(b=other)\n")).isFalse();
    assertThat(quoted("    fill(o, other)\n")).isFalse();
    assertThat(quoted("    del o['a']\n")).isFalse();
    assertThat(quoted("    o |= other\n")).isFalse();
    assertThat(quoted("    o = {'a': other}\n")).isFalse();
  }

  @Test
  void readingItWithItemsKeysOrValuesKeepsItQuoted() {
    assertThat(quoted("    z = [a for a in o.items()]\n")).isTrue();
    assertThat(quoted("    z = list(o.keys())\n")).isTrue();
  }
}
