package dev.ward.analysis.domain.python;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.ir.BasicBlock;
import dev.ward.analysis.domain.ir.ControlFlowGraph;
import dev.ward.analysis.domain.ir.FlowSite;
import dev.ward.analysis.domain.ir.FlowSiteKind;
import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.frontend.antlr.AntlrLanguageFrontend;
import java.util.List;
import org.junit.jupiter.api.Test;

/** A guard whose branch falls back to a safe value makes the name safe past the statement. */
class PythonGuardFallbacksTest {
  private static final String HEAD = "from flask import request\n\n\n";
  private static final String TAIL = "def check(url):\n    return False\n";

  private static List<String> uses(final String body) {
    final String source =
        HEAD + "def f():\n    t = request.args.get('n')\n    o = request.args.get('o')\n" + body
            + "    go(t)\n" + TAIL;
    final SourceUnit unit = new SourceUnit("m.py", AnalysisLanguage.PYTHON, source);
    final ControlFlowGraph graph =
        new PythonControlFlow()
            .lower(unit, new AntlrLanguageFrontend().parse(unit).tree()).graphs().stream()
            .filter(candidate -> "m#f".equals(candidate.body()))
            .findFirst()
            .orElseThrow();
    return graph.blocks().stream()
        .map(BasicBlock::sites)
        .flatMap(List::stream)
        .filter(site -> site.kind() == FlowSiteKind.VALIDATED)
        .filter(site -> site.name().startsWith("host:"))
        .map(FlowSite::name)
        .toList();
  }

  @Test
  void aFixedFallbackMakesTheNameSafe() {
    assertThat(uses("    if not check(t):\n        t = '/'\n")).containsExactly("host:check@0");
  }

  @Test
  void aNestedGuardOfTheSameNameMakesItSafe() {
    final String body =
        "    if not check(t):\n        t = request.args.get('r')\n"
            + "        if not check(t):\n            t = '/'\n";

    assertThat(uses(body)).containsExactly("host:check@0");
  }

  @Test
  void aNestedGuardThatCannotProveTheNameMakesNone() {
    final String data =
        "    if not check(t):\n        t = request.args.get('r')\n"
            + "        if not check(t):\n            t = request.args.get('s')\n";
    final String other =
        "    if not check(t):\n        t = request.args.get('r')\n"
            + "        if not check(o):\n            t = '/'\n";
    final String plain =
        "    if not check(t):\n        t = request.args.get('r')\n"
            + "        if check(t):\n            t = '/'\n";
    final String elsed =
        "    if not check(t):\n        t = request.args.get('r')\n"
            + "        if not check(t):\n            t = '/'\n        else:\n            t = o\n";

    assertThat(uses(data)).isEmpty();
    assertThat(uses(other)).isEmpty();
    assertThat(uses(plain)).isEmpty();
    assertThat(uses(elsed)).isEmpty();
  }

  @Test
  void aTruthyNameAndANegatedGuardOfItMakeTheNameSafe() {
    assertThat(uses("    if t and not check(t):\n        t = '/'\n")).containsExactly(
        "host:check@0"
    );
    assertThat(uses("    if not check(t) and t:\n        t = '/'\n")).containsExactly(
        "host:check@0"
    );
  }

  @Test
  void otherConjunctionsMakeNone() {
    assertThat(uses("    if o and not check(t):\n        t = '/'\n")).isEmpty();
    assertThat(uses("    if t and check(t):\n        t = '/'\n")).isEmpty();
    assertThat(uses("    if t or check(t):\n        t = '/'\n")).isEmpty();
    assertThat(uses("    if t and o and not check(t):\n        t = '/'\n")).isEmpty();
    assertThat(uses("    if not t and not check(t):\n        t = '/'\n")).isEmpty();
    assertThat(uses("    if t and not check(t):\n        t = o\n")).isEmpty();
    assertThat(uses("    if t and not check(t):\n        o = '/'\n")).isEmpty();
  }

  @Test
  void aGroupOfOrOperandsWithTheNameMakesTheNameSafe() {
    final String body = "    if (t or o) and not check(t):\n        t = '/'\n";
    final String last = "    if (o or t) and not check(t):\n        t = '/'\n";
    final String inner = "    if (o or (x or t)) and not check(t):\n        t = '/'\n";

    assertThat(uses(body)).containsExactly("host:check@0");
    assertThat(uses(last)).containsExactly("host:check@0");
    assertThat(uses(inner)).containsExactly("host:check@0");
  }

  @Test
  void aGroupThatCanBeFalseWhileTheNameIsTruthyMakesNone() {
    assertThat(uses("    if (o or x) and not check(t):\n        t = '/'\n")).isEmpty();
    assertThat(uses("    if (t and o) and not check(t):\n        t = '/'\n")).isEmpty();
    assertThat(uses("    if (t or o) or not check(t):\n        t = o\n")).isEmpty();
    assertThat(uses("    if (t or o) and check(t):\n        t = '/'\n")).isEmpty();
  }
}
