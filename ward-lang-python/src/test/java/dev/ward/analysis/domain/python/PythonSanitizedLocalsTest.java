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
  static final String HEAD = "def f(connection, cursor, name, columns, x):\n";

  static SyntaxNode parse(final String source) {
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

  static Map<String, String> locals(final SyntaxNode function, final boolean editor) {
    return PythonSanitizedLocals.of(function, Map.of(), Map.of(), editor);
  }
}
