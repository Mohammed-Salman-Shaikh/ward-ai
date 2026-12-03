package dev.ward.analysis.domain.python;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tells whether a statement ends the path as a {@code raise} does: a bare call of a function that
 * never returns, or {@code assert False} and {@code assert 0}. The callee is resolved through the
 * imports of the file, so a local function named {@code abort} does not count. A function of the
 * file counts when its return annotation is {@code NoReturn} or {@code Never}, resolved the same
 * way, and so does one that another file of the project declares so and this file imports, by an
 * absolute or a relative import, and
 * {@code pytest.fail}, {@code pytest.skip}, {@code pytest.exit} and {@code pytest.xfail}.
 */
final class PythonNoReturnCalls {
  private static final Set<String> NEVER_RETURN =
      Set.of(
          "flask.abort",
          "werkzeug.abort",
          "werkzeug.exceptions.abort",
          "sys.exit",
          "os._exit",
          "os.abort",
          "pytest.fail",
          "pytest.skip",
          "pytest.exit",
          "pytest.xfail",
          "_pytest.outcomes.fail",
          "_pytest.outcomes.skip",
          "_pytest.outcomes.exit",
          "_pytest.outcomes.xfail"
      );
  private static final Set<String> NEVER_TYPES =
      Set.of(
          "typing.NoReturn",
          "typing.Never",
          "typing_extensions.NoReturn",
          "typing_extensions.Never"
      );
  private static final Set<String> FALSE_LITERALS = Set.of("False", "0");
  private static final Pattern CALL = Pattern.compile("^([A-Za-z_][\\w.]*)\\(.*\\)$");
  private static final Pattern QUOTES = Pattern.compile("^['\"]|['\"]$");
  private static final String DOT = ".";
  private static final String ARROW = "->";
  private static final String COLON = ":";
  private static final String COMMA = ",";
  private static final String ASSERT = "assert";
  private static final String FUNCDEF = "funcdef";
  private static final String BLOCK = "block";
  private static final int ASSERT_CONDITION = 1;
  private static final int ASSERT_SEPARATOR = 2;

  private PythonNoReturnCalls() {}

  /** Tells whether {@code statement} is a call that never returns or an assert that always fails. */
  static boolean isNoReturn(final SyntaxNode statement, final PythonFileFacts facts) {
    final List<String> tokens =
        PythonSyntax.tokens(statement).stream().map(PythonSyntax::text).toList();
    return isFailingAssert(tokens) || isNoReturnCall(String.join("", tokens), facts);
  }

  /**
   * The names of the functions defined at the top level of the file whose return annotation is
   * {@code NoReturn} or {@code Never}.
   */
  static Set<String> declared(final SyntaxNode tree, final Map<String, String> imports) {
    final Set<String> names = new HashSet<>();
    for (final SyntaxNode statement : PythonStatementLeaves.leaves(tree)) {
      final SyntaxNode definition =
          "decorated".equals(statement.kind())
              ? PythonSyntax.firstOfKind(statement, FUNCDEF).orElse(statement)
              : statement;
      if (FUNCDEF.equals(definition.kind()) && returnsNever(definition, imports)) {
        PythonSyntax.firstOfKind(definition, "name")
            .map(name -> PythonSyntax.text(PythonSyntax.tokens(name).get(0)))
            .ifPresent(names::add);
      }
    }
    return names;
  }

  private static boolean isFailingAssert(final List<String> tokens) {
    return tokens.size() > ASSERT_CONDITION
        && ASSERT.equals(tokens.get(0))
        && FALSE_LITERALS.contains(tokens.get(ASSERT_CONDITION))
        && (tokens.size() == ASSERT_SEPARATOR || COMMA.equals(tokens.get(ASSERT_SEPARATOR)));
  }

  private static boolean isNoReturnCall(final String text, final PythonFileFacts facts) {
    final Matcher call = CALL.matcher(text);
    if (!call.matches()) {
      return false;
    }
    final String callee = call.group(1);
    if (facts.never().local().contains(callee) && !facts.never().imports().containsKey(callee)) {
      return true;
    }
    return resolve(callee, facts.never().imports())
        .filter(name -> NEVER_RETURN.contains(name) || facts.never().callables().contains(name))
        .isPresent();
  }

  private static boolean returnsNever(
      final SyntaxNode definition,
      final Map<String,
      String> imports
  ) {
    final List<String> tokens =
        definition.children().stream()
            .filter(child -> !BLOCK.equals(child.kind()))
            .flatMap(child -> PythonSyntax.tokens(child).stream())
            .map(PythonSyntax::text)
            .toList();
    final int arrow = tokens.indexOf(ARROW);
    if (arrow < 0) {
      return false;
    }
    final List<String> annotation = tokens.subList(arrow + 1, tokens.size());
    final int colon = annotation.indexOf(COLON);
    final String text =
        QUOTES.matcher(
            String.join("", colon < 0 ? annotation : annotation.subList(0, colon))
        ).replaceAll("");
    return resolve(text, imports).filter(NEVER_TYPES::contains).isPresent();
  }

  /** The full dotted name {@code name} stands for through the imports, when its root is imported. */
  static Optional<String> resolve(final String name, final Map<String, String> imports) {
    final int dot = name.indexOf(DOT);
    final String module = imports.get(dot < 0 ? name : name.substring(0, dot));
    return module == null
        ? Optional.empty()
        : Optional.of(dot < 0 ? module : module + name.substring(dot));
  }
}
