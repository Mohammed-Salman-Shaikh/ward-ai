package dev.ward.analysis.domain.python;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.frontend.antlr.AntlrLanguageFrontend;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** A join over a quoted dict, made of its loop variables and literals, is quoted. */
class PythonQuotedJoinsTest {
  private static final String HEAD =
      "def f(connection, name, other, params):\n"
          + "    o = {'a': connection.ops.quote_name(name)}\n";

  private static boolean quoted(final String join) {
    final SourceUnit unit =
        new SourceUnit("m.py", AnalysisLanguage.PYTHON, HEAD + "    c = " + join + "\n");
    final SyntaxNode tree = new AntlrLanguageFrontend().parse(unit).tree();
    final SyntaxNode function = PythonSyntax.firstOfKind(tree, "funcdef").orElseThrow();
    return PythonSanitizedLocals.of(function, Map.of(), Map.of(), false).containsKey("c");
  }

  @Test
  void aJoinOfTheLoopVariablesOverTheItemsIsQuoted() {
    assertThat(quoted("', '.join(f'{k}={v}' for k, v in o.items())")).isTrue();
    assertThat(quoted("', '.join([f'{k}={v}' for k, v in o.items()])")).isTrue();
    assertThat(quoted("', '.join(k + '=' + v for k, v in o.items())")).isTrue();
    assertThat(quoted("', '.join('%s=%s' % (k, v) for k, v in o.items())")).isTrue();
  }

  @Test
  void aJoinOverTheKeysOrTheValuesIsQuoted() {
    assertThat(quoted("', '.join(k for k in o.keys())")).isTrue();
    assertThat(quoted("', '.join(v for v in o.values())")).isTrue();
  }

  @Test
  void aJoinThatUsesAnOutsideNameACallOrAnotherShapeIsNotQuoted() {
    assertThat(quoted("', '.join(f'{k}={other}' for k, v in o.items())")).isFalse();
    assertThat(quoted("', '.join(k + other for k, v in o.items())")).isFalse();
    assertThat(quoted("', '.join(str(k) for k, v in o.items())")).isFalse();
    assertThat(quoted("', '.join(f'{k.upper()}' for k, v in o.items())")).isFalse();
    assertThat(quoted("', '.join(k for k in o.items())")).isFalse();
    assertThat(quoted("', '.join(k for k, v in o.items() if v)")).isFalse();
    assertThat(quoted("', '.join(k for k, v in other.items())")).isFalse();
  }

  @Test
  void aJoinOverADictThatIsNotQuotedIsNotQuoted() {
    assertThat(quoted("', '.join(f'{k}={v}' for k, v in params.items())")).isFalse();
    assertThat(quoted("sep.join(f'{k}={v}' for k, v in o.items())")).isFalse();
    assertThat(quoted("', '.join(f'{k}={v}' for k, v in o.items()) + other")).isFalse();
  }
}
