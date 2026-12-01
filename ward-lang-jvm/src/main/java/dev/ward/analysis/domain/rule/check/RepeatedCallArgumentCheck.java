package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.FactNeed;
import dev.ward.analysis.domain.rule.RuleMatch;
import dev.ward.analysis.domain.types.CallTarget;
import dev.ward.analysis.domain.types.FactKind;
import dev.ward.analysis.domain.types.UnitTypeFacts;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reports a method or constructor that passes the same variable as the first argument to two calls
 * of the given methods, as in {@code checkNotNull(a); checkNotNull(a);}. A call counts only when the
 * type facts resolve it to one of the declaring types; without facts nothing is reported.
 */
public final class RepeatedCallArgumentCheck extends FactsCheck {
  private static final String EXPRESSION = "expression";
  private static final FactNeed NEED = new FactNeed(Set.of(EXPRESSION), Set.of(FactKind.CALL));

  private final Set<String> declaringTypes;
  private final Pattern call;
  private final String message;

  /**
   * Creates the check.
   *
   * @param declaringTypes qualified names of the types that declare the called methods
   * @param names simple names of the called methods
   * @param message the message reported at the method or constructor
   */
  public RepeatedCallArgumentCheck(
      final Set<String> declaringTypes,
      final Set<String> names,
      final String message
  ) {
    super(NEED);
    this.declaringTypes = Set.copyOf(declaringTypes);
    this.call =
        Pattern.compile("^(?:[\\w.]+\\.)?(?:" + String.join("|", names) + ")\\((\\w+)[,)]");
    this.message = Objects.requireNonNull(message, "message");
  }

  @Override
  List<RuleMatch> check(final SyntaxNode root, final UnitTypeFacts types) {
    final List<RuleMatch> matches = new ArrayList<>();
    final Set<String> kinds = Set.of(MemberDeclarations.METHOD, MemberDeclarations.CONSTRUCTOR);
    for (final SyntaxWalk.Visit visit : SyntaxWalk.visits(root, kinds)) {
      if (repeats(visit.node(), types)) {
        matches.add(CheckSupport.at(visit.node().span(), message));
      }
    }
    return List.copyOf(matches);
  }

  private boolean repeats(final SyntaxNode body, final UnitTypeFacts types) {
    final Set<String> seen = new HashSet<>();
    for (final SyntaxNode node : SyntaxWalk.descendants(body)) {
      final Matcher matcher = call.matcher(SyntaxWalk.text(node));
      if (EXPRESSION.equals(node.kind())
          && matcher.find()
          && types.callTarget(node.span()).filter(this::declares).isPresent()
          && !seen.add(matcher.group(1))) {
        return true;
      }
    }
    return false;
  }

  private boolean declares(final CallTarget target) {
    return declaringTypes.contains(target.declaringType().name());
  }
}
