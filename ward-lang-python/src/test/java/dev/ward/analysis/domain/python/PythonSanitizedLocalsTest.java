package dev.ward.analysis.domain.python;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.frontend.antlr.AntlrLanguageFrontend;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** A local bound once to a quoted identifier is read as the quoted identifier. */
class PythonSanitizedLocalsTest {
  private static final String HEAD = "def f(connection, cursor, name, columns, x):\n";

  private static SyntaxNode parse(final String source) {
    final SourceUnit unit = new SourceUnit("m.py", AnalysisLanguage.PYTHON, source);
    return new AntlrLanguageFrontend().parse(unit).tree();
  }

  private static boolean reports(final String body) {
    final AliasedTextCheck check =
        new AliasedTextCheck(
            Set.of("atom_expr"),
            Pattern.compile("^cursor\\.execute\\((?!.*schema_editor\\.quote_name\\(x\\)).*$"),
            "m"
        );
    return !check.matches(parse(HEAD + body)).isEmpty();
  }

  @Test
  void quotedLocalIsReadThroughItsAssignment() {
    assertThat(
        reports("    t = connection.ops.quote_name(name)\n    cursor.execute(\"SELECT %s\" % t)\n")
    ).isFalse();
  }

  @Test
  void joinOfQuotedItemsIsQuoted() {
    assertThat(
        reports(
            "    c = \", \".join(connection.ops.quote_name(i) for i in columns)\n"
                + "    cursor.execute(c)\n"
        )
    ).isFalse();
  }

  @Test
  void joinOverRawItemsIsNotQuoted() {
    assertThat(reports("    c = \", \".join(i for i in columns)\n    cursor.execute(c)\n"))
        .isTrue();
  }

  @Test
  void reboundParameterAndAugmentedLocalsAreNotQuoted() {
    final SyntaxNode tree =
        parse(
            HEAD
                + "    a = connection.ops.quote_name(name)\n    a = name\n"
                + "    b = connection.ops.quote_name(name)\n    b += name\n"
                + "    name = connection.ops.quote_name(name)\n"
        );
    final SyntaxNode function = PythonSyntax.firstOfKind(tree, "funcdef").orElseThrow();
    assertThat(locals(function, false).keySet()).doesNotContain("a", "b", "name");
  }

  private static Map<String, String> locals(final SyntaxNode function, final boolean editor) {
    return PythonSanitizedLocals.of(function, Map.of(), Map.of(), editor);
  }

  private static Map<String, String> dicts(final String body, final boolean editor) {
    final SyntaxNode function =
        PythonSyntax.firstOfKind(parse(HEAD + body), "funcdef").orElseThrow();
    return locals(function, editor);
  }

  @Test
  void dictOfQuotedValuesAndFixedStringsIsQuoted() {
    final String body =
        "    q = connection.ops.quote_name(name)\n"
            + "    p = {'a': q, 'b': 'x', 'c': connection.ops.quote_name(x)}\n";

    assertThat(dicts(body, false)).containsKeys("q", "p");
  }

  @Test
  void dictThatIsMutatedPassedOrHoldsRawValuesIsNotQuoted() {
    final String raw = "    p = {'a': name}\n";
    final String indexed = "    p = {'a': connection.ops.quote_name(name)}\n    p['b'] = name\n";
    final String updated =
        "    p = {'a': connection.ops.quote_name(name)}\n    p.update(b=name)\n";
    final String passed = "    p = {'a': connection.ops.quote_name(name)}\n    fill(p, name)\n";
    final String rebound =
        "    p = {'a': connection.ops.quote_name(name)}\n    p = {'a': name}\n";

    assertThat(dicts(raw, false)).doesNotContainKey("p");
    assertThat(dicts(indexed, false)).doesNotContainKey("p");
    assertThat(dicts(updated, false)).doesNotContainKey("p");
    assertThat(dicts(passed, false)).doesNotContainKey("p");
    assertThat(dicts(rebound, false)).doesNotContainKey("p");
  }

  @Test
  void selfQuotesOnlyInASchemaEditor() {
    final String body = "    t = self.quote_name(name)\n";

    assertThat(dicts(body, true)).containsKey("t");
    assertThat(dicts(body, false)).doesNotContainKey("t");
  }

  @Test
  void selfOfASchemaEditorSubclassIsReadAsTheEditor() {
    final String editor =
        "class E(BaseDatabaseSchemaEditor):\n    def f(self, c, n):\n"
            + "        c.execute('DROP %s' % self.quote_name(n))\n";
    final String other =
        "class E(Base):\n    def f(self, c, n):\n"
            + "        c.execute('DROP %s' % self.quote_name(n))\n";
    final AliasedTextCheck check =
        new AliasedTextCheck(
            Set.of("atom_expr"),
            Pattern.compile("^c\\.execute\\(.*\\bself\\.quote_name"),
            "m"
        );

    assertThat(check.matches(parse(editor))).isEmpty();
    assertThat(check.matches(parse(other))).hasSize(1);
  }
}
