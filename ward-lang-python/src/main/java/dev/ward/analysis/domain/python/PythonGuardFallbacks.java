package dev.ward.analysis.domain.python;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.python.PythonTokens.Range;
import dev.ward.analysis.domain.python.PythonValidatedSites.Use;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Finds the guards past which a name is safe on both paths: {@code if not check(x): x = <fixed>},
 * where the branch may end in another such guard on the same name, and {@code if x and not
 * check(x): x = <fixed>}, where a falsy {@code x} is no redirect target and no query text.
 *
 * <p>shortcut: only a lone {@code if} without {@code else}, and the last statement of a branch that
 * assigns the name decides; upgrade with the flow of the graph.
 */
final class PythonGuardFallbacks {
  private static final String IDENTIFIER = "[A-Za-z_]\\w*";
  private static final String NOT = "not";
  private static final String AND = "and";
  private static final String OR = "or";
  private static final String NAMED_EXPR = "namedexpr_test";
  private static final String BLOCK = "block";
  private static final String IF_STATEMENT = "if_stmt";
  private static final int CONJUNCTS = 2;

  private final PythonGuardRegions regions;

  PythonGuardFallbacks(final PythonGuardRegions regions) {
    this.regions = regions;
  }

  /** The uses that the statements past {@code if condition: branch} may rely on. */
  List<Use> past(final SyntaxNode condition, final SyntaxNode branch, final Set<String> bound) {
    return guards(PythonLiteralCollections.words(condition)).stream()
        .filter(use -> ends(branch, use, bound))
        .toList();
  }

  /** The uses of a condition that holds past a branch that runs when it is true. */
  private List<Use> guards(final List<String> tokens) {
    final List<Use> found = new ArrayList<>(
        regions.uses(PythonValidatedGuards.past(tokens), tokens)
    );
    found.addAll(conjunction(tokens));
    return found;
  }

  /** The uses of {@code x and not check(x)} and of {@code not check(x) and x}. */
  private List<Use> conjunction(final List<String> tokens) {
    final Range all = new Range(0, tokens.size());
    final List<Range> parts = PythonTokens.split(tokens, all, AND);
    if (parts.size() != CONJUNCTS || PythonTokens.has(tokens, all, OR)) {
      return List.of();
    }
    final List<Use> found = new ArrayList<>();
    for (int index = 0; index < CONJUNCTS; index++) {
      found.addAll(truthyAndNegated(tokens, parts.get(index), parts.get(1 - index)));
    }
    return found;
  }

  private List<Use> truthyAndNegated(
      final List<String> tokens,
      final Range truthy,
      final Range negated
  ) {
    final boolean name =
        truthy.to() - truthy.from() == 1
            && tokens.get(truthy.from()).matches(IDENTIFIER)
            && !NOT.equals(tokens.get(truthy.from()));
    if (!name
        || negated.to() - negated.from() < CONJUNCTS
        || !NOT.equals(tokens.get(negated.from()))) {
      return List.of();
    }
    final List<String> expected = List.of(tokens.get(truthy.from()));
    return PythonTokens.call(tokens, new Range(negated.from() + 1, negated.to()))
        .map(call -> regions.uses(List.of(call), tokens))
        .orElse(List.of())
        .stream()
        .filter(use -> expected.equals(use.tokens()))
        .toList();
  }

  /**
   * Whether the branch ends with the guarded name fixed, or proved by a nested guard of the same
   * validator whose own branch ends that way.
   */
  private boolean ends(final SyntaxNode branch, final Use outer, final Set<String> bound) {
    final String name = outer.tokens().get(0);
    final List<SyntaxNode> assigning =
        PythonStatementLeaves.leaves(branch).stream()
            .filter(leaf -> PythonAssignedNames.assigns(PythonLiteralCollections.words(leaf), name))
            .toList();
    if (assigning.isEmpty()) {
      return false;
    }
    final SyntaxNode last = assigning.get(assigning.size() - 1);
    return PythonFallbackValues.setsFixed(last, name, bound) || nested(last, outer, bound);
  }

  private boolean nested(final SyntaxNode leaf, final Use outer, final Set<String> bound) {
    final List<SyntaxNode> conditions = PythonFlowSyntax.children(leaf, NAMED_EXPR);
    final List<SyntaxNode> blocks = PythonFlowSyntax.children(leaf, BLOCK);
    if (!IF_STATEMENT.equals(leaf.kind()) || conditions.size() != 1 || blocks.size() != 1) {
      return false;
    }
    return guards(PythonLiteralCollections.words(conditions.get(0))).stream()
        .anyMatch(inner -> sameGuard(inner, outer) && ends(blocks.get(0), inner, bound));
  }

  private static boolean sameGuard(final Use inner, final Use outer) {
    return inner.name().equals(outer.name())
        && inner.qualifier().equals(outer.qualifier())
        && inner.receiver().equals(outer.receiver())
        && inner.tokens().equals(outer.tokens());
  }
}
