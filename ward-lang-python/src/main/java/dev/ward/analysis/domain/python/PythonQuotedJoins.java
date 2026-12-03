package dev.ward.analysis.domain.python;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.python.PythonTokens.Range;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Finds the joins that only join quoted values: {@code ", ".join(<element> for k, v in
 * d.items())}, or a list comprehension of it, where {@code d} is a dict that holds quoted or fixed
 * values under string-literal keys, and the element is made of the loop variables and string
 * literals only: the variables, an f-string over them, or {@code +} and {@code %} of them.
 *
 * <p>shortcut: the loop has one {@code for} and no condition, and the loop variables are plain
 * names; upgrade when a project joins with a filtered or nested loop.
 */
final class PythonQuotedJoins {
  private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_]\\w*");
  private static final Pattern STRING = Pattern.compile(PythonSanitizedLocals.STRING);
  private static final Set<String> VIEWS = Set.of("items", "keys", "values");
  private static final Set<String> JOINERS = Set.of("+", "%", "(", ")", ",");
  private static final String ITEMS = "items";
  private static final String JOIN_HEAD = "join";
  private static final String FOR = "for";
  private static final String IN = "in";
  private static final String OPEN = "(";
  private static final String CLOSE = ")";
  private static final String LIST_OPEN = "[";
  private static final String LIST_CLOSE = "]";
  private static final String MEMBER = ".";
  private static final String ATOM_EXPR = "atom_expr";
  private static final int HEAD_LENGTH = 4;
  private static final int VIEW_LENGTH = 5;
  private static final int ITEM_VARIABLES = 2;
  private static final int PAIR = 2;
  private static final int VIEW_NAME = 2;

  private PythonQuotedJoins() {}

  /**
   * The tokens under {@code node} that stand in a quoted join, mapped to the text that replaces
   * them: {@code text} for the first token of each join, and nothing for the others.
   *
   * @param node the expression to read
   * @param locals the locals of the scope, whose dict entries have the value {@code dict}
   * @param dict the value that marks a quoted dict in {@code locals}
   * @param text the text that stands for a quoted join
   */
  static Map<SyntaxNode, String> replacements(
      final SyntaxNode node,
      final Map<String,
      String> locals,
      final String dict,
      final String text
  ) {
    final Set<String> dicts = new HashSet<>();
    locals.forEach(
        (name, value) -> {
          if (dict.equals(value)) {
            dicts.add(name);
          }
        }
    );
    final Map<SyntaxNode, String> replaced = new HashMap<>();
    if (!dicts.isEmpty()) {
      final List<SyntaxNode> joins = new ArrayList<>();
      collect(node, dicts, joins);
      joins.forEach(join -> mark(join, text, replaced));
    }
    return replaced;
  }

  private static void mark(
      final SyntaxNode join,
      final String text,
      final Map<SyntaxNode,
      String> replaced
  ) {
    final List<SyntaxNode> tokens = PythonSyntax.tokens(join);
    tokens.forEach(token -> replaced.put(token, ""));
    replaced.put(tokens.get(0), text);
  }

  private static void collect(
      final SyntaxNode node,
      final Set<String> dicts,
      final List<SyntaxNode> found
  ) {
    if (ATOM_EXPR.equals(node.kind()) && isQuotedJoin(
        PythonLiteralCollections.words(node),
        dicts
    )) {
      found.add(node);
      return;
    }
    node.children().forEach(child -> collect(child, dicts, found));
  }

  private static boolean isQuotedJoin(final List<String> tokens, final Set<String> dicts) {
    final int last = tokens.size() - 1;
    if (tokens.size() <= HEAD_LENGTH
        || !STRING.matcher(tokens.get(0)).matches()
        || !MEMBER.equals(tokens.get(1))
        || !JOIN_HEAD.equals(tokens.get(VIEW_NAME))
        || !OPEN.equals(tokens.get(HEAD_LENGTH - 1))
        || PythonTokens.closeOf(tokens, HEAD_LENGTH - 1) != last) {
      return false;
    }
    return isLoop(tokens.subList(HEAD_LENGTH, last), dicts);
  }

  /** The loop {@code element for variables in d.items()}, possibly in square brackets. */
  private static boolean isLoop(final List<String> inside, final Set<String> dicts) {
    final boolean listed =
        !inside.isEmpty()
            && LIST_OPEN.equals(inside.get(0))
            && PythonTokens.closeOf(inside, 0) == inside.size() - 1
            && LIST_CLOSE.equals(inside.get(inside.size() - 1));
    final List<String> loop = listed ? inside.subList(1, inside.size() - 1) : inside;
    final List<Range> clauses = PythonTokens.split(loop, new Range(0, loop.size()), FOR);
    if (clauses.size() != PAIR) {
      return false;
    }
    final List<String> rest = loop.subList(clauses.get(1).from(), clauses.get(1).to());
    final List<Range> sides = PythonTokens.split(rest, new Range(0, rest.size()), IN);
    if (sides.size() != PAIR) {
      return false;
    }
    final List<String> variables =
        rest.subList(sides.get(0).from(), sides.get(0).to()).stream()
            .filter(token -> !",".equals(token))
            .toList();
    final List<String> view = rest.subList(sides.get(1).from(), sides.get(1).to());
    final List<String> element = loop.subList(clauses.get(0).from(), clauses.get(0).to());
    return isView(view, variables, dicts) && isElement(element, variables);
  }

  /** {@code d.items()} with two variables, {@code d.keys()} or {@code d.values()} with one. */
  private static boolean isView(
      final List<String> view,
      final List<String> variables,
      final Set<String> dicts
  ) {
    final boolean named = variables.stream().allMatch(v -> IDENTIFIER.matcher(v).matches());
    final boolean shaped =
        view.size() == VIEW_LENGTH
            && dicts.contains(view.get(0))
            && MEMBER.equals(view.get(1))
            && VIEWS.contains(view.get(VIEW_NAME))
            && OPEN.equals(view.get(VIEW_NAME + 1))
            && CLOSE.equals(view.get(VIEW_NAME + PAIR));
    final int expected = ITEMS.equals(view.size() > VIEW_NAME ? view.get(VIEW_NAME) : "")
        ? ITEM_VARIABLES
        : 1;
    return named && shaped && variables.size() == expected;
  }

  private static boolean isElement(final List<String> element, final List<String> variables) {
    return !element.isEmpty()
        && element.stream().allMatch(token -> isPart(token, variables));
  }

  private static boolean isPart(final String token, final List<String> variables) {
    if (PythonFStrings.isFString(token)) {
      return PythonFStringCalls.calls(token).isEmpty()
          && PythonFStrings.names(token).stream().allMatch(use -> variables.contains(use.name()));
    }
    return variables.contains(token) || STRING.matcher(token).matches() || JOINERS.contains(token);
  }
}
