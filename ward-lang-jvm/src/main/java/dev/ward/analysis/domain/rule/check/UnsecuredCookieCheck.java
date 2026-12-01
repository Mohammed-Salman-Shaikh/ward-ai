package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.FactNeed;
import dev.ward.analysis.domain.rule.RuleMatch;
import dev.ward.analysis.domain.types.CallTarget;
import dev.ward.analysis.domain.types.FactKind;
import dev.ward.analysis.domain.types.UnitTypeFacts;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reports {@code response.addCookie(cookie)} on a servlet response when the same method or
 * constructor creates {@code cookie} with {@code new Cookie(...)} and never calls {@code
 * cookie.setSecure(...)} with any argument. A cookie that comes from a parameter, a field or
 * another call is not followed, and neither is a call on another type with the same name.
 */
public final class UnsecuredCookieCheck extends FactsCheck {
  private static final String EXPRESSION = "expression";
  private static final String ADD_COOKIE = "addCookie";
  private static final Pattern CALL = Pattern.compile("^(?:\\w+\\.)*addCookie\\((\\w+)\\)$");
  private static final FactNeed NEED =
      new FactNeed(Set.of(EXPRESSION), Set.of(FactKind.CALL, FactKind.TYPE));

  private final Set<String> responses;
  private final String message;

  /**
   * Creates the check.
   *
   * @param responses qualified names of the types that declare the {@code addCookie} method
   * @param message the message reported at the call
   */
  public UnsecuredCookieCheck(final Set<String> responses, final String message) {
    super(NEED);
    this.responses = Set.copyOf(responses);
    this.message = Objects.requireNonNull(message, "message");
  }

  @Override
  List<RuleMatch> check(final SyntaxNode root, final UnitTypeFacts types) {
    final List<RuleMatch> matches = new ArrayList<>();
    final Set<String> kinds =
        Set.of(MemberDeclarations.METHOD, MemberDeclarations.CONSTRUCTOR);
    for (final SyntaxWalk.Visit visit : SyntaxWalk.visits(root, kinds)) {
      final List<SyntaxNode> nodes = SyntaxWalk.descendants(visit.node());
      for (final SyntaxNode call : nodes) {
        if (EXPRESSION.equals(call.kind()) && unsecured(call, nodes, types)) {
          matches.add(CheckSupport.at(call.span(), message));
        }
      }
    }
    return List.copyOf(matches);
  }

  private boolean unsecured(
      final SyntaxNode call,
      final List<SyntaxNode> nodes,
      final UnitTypeFacts types
  ) {
    final Matcher matcher = CALL.matcher(SyntaxWalk.text(call));
    return matcher.matches()
        && types.callTarget(call.span()).filter(this::isAddCookie).isPresent()
        && created(nodes, matcher.group(1))
        && !secured(nodes, matcher.group(1));
  }

  private boolean isAddCookie(final CallTarget target) {
    return ADD_COOKIE.equals(target.name()) && responses.contains(target.declaringType().name());
  }

  private static boolean created(final List<SyntaxNode> nodes, final String variable) {
    final Pattern creation =
        Pattern.compile("^" + Pattern.quote(variable) + "=new[\\w.]*Cookie\\(.*\\)$");
    return nodes.stream().anyMatch(node -> creation.matcher(SyntaxWalk.text(node)).matches());
  }

  private static boolean secured(final List<SyntaxNode> nodes, final String variable) {
    final Pattern call = Pattern.compile("^" + Pattern.quote(variable) + "\\.setSecure\\(.+\\)$");
    return nodes.stream().anyMatch(node -> call.matcher(SyntaxWalk.text(node)).matches());
  }
}
