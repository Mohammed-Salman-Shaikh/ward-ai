package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Reports a loop that iterates a name directly and changes that name in its body, like pylint
 * {@code modified-iterating-dict}, {@code modified-iterating-list} and {@code
 * modified-iterating-set}. The kind of the name is read from the plain assignments of the nearest
 * scope that binds it, to a literal or a constructor call of its kind; a name of unknown type, a
 * parameter, or a name the loop body assigns again is not judged. A change that is followed by a
 * {@code break} of the loop, a {@code return} or a {@code raise} ends the iteration and is not
 * reported.
 */
public final class ModifiedIterationCheck implements RuleCheck {
  /** The container kinds the check knows, one per rule. */
  public enum Kind {
    /** A dict: keys added, deleted or popped while iterating it. */
    DICT,
    /** A list: items added, removed or popped while iterating it. */
    LIST,
    /** A set: items added, removed or popped while iterating it. */
    SET
  }

  private static final Set<String> NESTED = Set.of("funcdef", "classdef", "lambdef");
  private static final Map<String, Kind> CONSTRUCTORS =
      Map.of("dict", Kind.DICT, "list", Kind.LIST, "set", Kind.SET);
  private static final Map<Kind, Set<String>> METHODS =
      Map.of(
          Kind.DICT,
          Set.of("pop", "popitem", "update", "clear", "setdefault"),
          Kind.LIST,
          Set.of("append", "extend", "insert", "remove", "pop", "clear"),
          Kind.SET,
          Set.of("add", "discard", "remove", "pop", "clear", "update")
      );
  private static final String TRAILER = "trailer";
  private static final String ATOM_EXPR = "atom_expr";
  private static final String OPEN_CALL = "(";
  private static final String OPEN_INDEX = "[";
  private static final String DOT = ".";
  private final Kind kind;
  private final String message;

  /**
   * Creates the check.
   *
   * @param kind the container kind to judge
   * @param message the message of each finding
   */
  public ModifiedIterationCheck(final Kind kind, final String message) {
    this.kind = Objects.requireNonNull(kind, "kind");
    this.message = Objects.requireNonNull(message, "message");
  }

  @Override
  public List<RuleMatch> matches(final SyntaxNode root) {
    final List<RuleMatch> found = new ArrayList<>();
    for (final SyntaxWalk.Visit visit : SyntaxWalk.visits(root, Set.of("for_stmt"))) {
      if (modifiesIterated(visit)) {
        found.add(new RuleMatch(visit.node().span(), message));
      }
    }
    return List.copyOf(found);
  }

  private boolean modifiesIterated(final SyntaxWalk.Visit visit) {
    final List<SyntaxNode> children = visit.node().children();
    final int in = indexOfIn(children);
    final Optional<SyntaxNode> body = FunctionBodies.child(visit.node(), "block");
    if (in < 0 || in + 1 >= children.size() || body.isEmpty()) {
      return false;
    }
    final Optional<String> name = NameBindings.bareName(children.get(in + 1));
    return name.isPresent()
        && isKind(visit.ancestors(), name.get())
        && NameBindings.valuesOf(body.get(), name.get()).isEmpty()
        && changes(body.get(), new ArrayList<>(), name.get());
  }

  private static int indexOfIn(final List<SyntaxNode> children) {
    for (int index = 0; index < children.size(); index++) {
      if (NameBindings.token(children.get(index), "in")) {
        return index;
      }
    }
    return -1;
  }

  /** True when the nearest scope that binds the name gives it a value of this kind. */
  private boolean isKind(final List<SyntaxNode> ancestors, final String name) {
    boolean innermost = true;
    for (int index = ancestors.size() - 1; index >= 0; index--) {
      final SyntaxNode scope = ancestors.get(index);
      final boolean isScope = index == 0 || FunctionBodies.SCOPES.contains(scope.kind());
      // A class body is not visible from the methods inside it.
      if (isScope && (innermost || !SyntaxKinds.CLASSDEF.equals(scope.kind()))) {
        innermost = false;
        final List<SyntaxNode> values = NameBindings.valuesOf(scope, name);
        if (FunctionBodies.parameterNames(scope).contains(name)) {
          return false;
        }
        if (!values.isEmpty()) {
          return values.stream().anyMatch(value -> kindOf(value).filter(kind::equals).isPresent());
        }
      }
    }
    return false;
  }

  private static Optional<Kind> kindOf(final SyntaxNode value) {
    final SyntaxNode node = UnassignedCallExpressionCheck.unwrap(value);
    if ("atom".equals(node.kind())) {
      return literalKind(node);
    }
    final List<SyntaxNode> parts = node.children();
    if (ATOM_EXPR.equals(node.kind()) && parts.size() == 2 && startsWith(parts.get(1), OPEN_CALL)) {
      return Optional.ofNullable(CONSTRUCTORS.get(SyntaxWalk.text(parts.get(0))));
    }
    return Optional.empty();
  }

  private static Optional<Kind> literalKind(final SyntaxNode atom) {
    final List<SyntaxNode> parts = atom.children();
    if (NameBindings.token(parts.get(0), OPEN_INDEX)) {
      return Optional.of(Kind.LIST);
    }
    if (!NameBindings.token(parts.get(0), "{")) {
      return Optional.empty();
    }
    final boolean pairs =
        parts.size() == 2
            || parts.get(1).children().stream()
                .anyMatch(part -> NameBindings.token(part, ":") || NameBindings.token(part, "**"));
    return Optional.of(pairs ? Kind.DICT : Kind.SET);
  }

  /** True when a change of the name sits in {@code node} and does not end the loop. */
  private boolean changes(final SyntaxNode node, final List<SyntaxNode> path, final String name) {
    if (NESTED.contains(node.kind())) {
      return false;
    }
    if (mutates(node, name)) {
      return !LoopExits.follows(path, node);
    }
    path.add(node);
    boolean found = false;
    for (final SyntaxNode child : node.children()) {
      found = found || changes(child, path, name);
    }
    path.remove(path.size() - 1);
    return found;
  }

  private boolean mutates(final SyntaxNode node, final String name) {
    return switch (node.kind()) {
      case ATOM_EXPR -> calls(node, name);
      case "del_stmt" ->
          kind != Kind.SET
              && SyntaxWalk.descendants(node).stream().anyMatch(part -> indexed(part, name));
      case "expr_stmt" ->
          kind == Kind.DICT
              && NameBindings.targets(node).stream()
                  .anyMatch(target -> indexed(UnassignedCallExpressionCheck.unwrap(target), name));
      default -> false;
    };
  }

  /** True for {@code name.method(...)} with a method that changes this kind of container. */
  private boolean calls(final SyntaxNode atomExpr, final String name) {
    final List<SyntaxNode> parts = atomExpr.children();
    if (parts.size() < 3 || !SyntaxWalk.text(parts.get(0)).equals(name)) {
      return false;
    }
    final List<SyntaxNode> access = SyntaxWalk.leaves(parts.get(1));
    return TRAILER.equals(parts.get(1).kind())
        && access.size() == 2
        && DOT.equals(SyntaxWalk.text(access.get(0)))
        && METHODS.get(kind).contains(SyntaxWalk.text(access.get(1)))
        && startsWith(parts.get(2), OPEN_CALL);
  }

  /** True for {@code name[...]} and nothing more. */
  private static boolean indexed(final SyntaxNode node, final String name) {
    final List<SyntaxNode> parts = node.children();
    return ATOM_EXPR.equals(node.kind())
        && parts.size() == 2
        && SyntaxWalk.text(parts.get(0)).equals(name)
        && startsWith(parts.get(1), OPEN_INDEX);
  }

  private static boolean startsWith(final SyntaxNode trailer, final String token) {
    return TRAILER.equals(trailer.kind())
        && SyntaxWalk.firstLeaf(trailer).map(SyntaxWalk::text).filter(token::equals).isPresent();
  }
}
