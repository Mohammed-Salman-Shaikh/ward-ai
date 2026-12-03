package dev.ward.analysis.domain.python;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** A dict bound once to quoted values, and {@code self.quote_name} in a schema editor, are quoted. */
class PythonSanitizedDictsTest {
  private static Map<String, String> dicts(final String body, final boolean editor) {
    final SyntaxNode function =
        PythonSyntax.firstOfKind(
            PythonSanitizedLocalsTest.parse(PythonSanitizedLocalsTest.HEAD + body),
            "funcdef"
        ).orElseThrow();
    return PythonSanitizedLocalsTest.locals(function, editor);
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

    assertThat(check.matches(PythonSanitizedLocalsTest.parse(editor))).isEmpty();
    assertThat(check.matches(PythonSanitizedLocalsTest.parse(other))).hasSize(1);
  }
}
