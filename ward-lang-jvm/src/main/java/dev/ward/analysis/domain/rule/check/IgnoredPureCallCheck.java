package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.FactNeed;
import dev.ward.analysis.domain.rule.FlowView;
import dev.ward.analysis.domain.rule.RuleMatch;
import dev.ward.analysis.domain.rule.ScopeView;
import dev.ward.analysis.domain.types.CallTarget;
import dev.ward.analysis.domain.types.UnitTypeFacts;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Reports an expression statement that drops the result of a call that does nothing else: a known
 * pure JDK method (the given {@link CallMatchCheck}), a record accessor of this file, or a getter
 * of this file whose body only returns a field. A call whose target is unknown is never reported.
 */
public final class IgnoredPureCallCheck implements RuleCheck {
  private static final String EXPRESSION = "expression";
  private static final String STATEMENT = "statement";
  private static final String RECORD = "recordDeclaration";
  private static final String COMPONENT = "recordComponent";
  private static final String IDENTIFIER = "identifier";
  private static final int STATEMENT_PARTS = 2;
  private static final Pattern FIELD_RETURN = Pattern.compile("\\{return(this\\.)?\\w+;\\}$");

  private final CallMatchCheck jdkCalls;
  private final String message;

  /**
   * Creates the check.
   *
   * @param jdkCalls the check that finds the dropped results of pure library methods
   * @param message the message reported at the statement of a source accessor
   */
  public IgnoredPureCallCheck(final CallMatchCheck jdkCalls, final String message) {
    this.jdkCalls = Objects.requireNonNull(jdkCalls, "jdkCalls");
    this.message = Objects.requireNonNull(message, "message");
  }

  @Override
  public FactNeed needs() {
    return jdkCalls.needs();
  }

  @Override
  public List<RuleMatch> matches(final SyntaxNode root) {
    return List.of();
  }

  @Override
  public List<RuleMatch> matches(
      final SyntaxNode root,
      final FlowView flow,
      final ScopeView scopes,
      final UnitTypeFacts facts,
      final SourceUnit unit
  ) {
    final List<RuleMatch> matches =
        new ArrayList<>(jdkCalls.matches(root, flow, scopes, facts, unit));
    final Map<String, Set<String>> pure = pureAccessors(root);
    SyntaxWalk.visits(root, Set.of(STATEMENT)).stream()
        .map(SyntaxWalk.Visit::node)
        .filter(statement -> dropsAccessor(statement, facts, pure))
        .forEach(statement -> matches.add(CheckSupport.at(statement.span(), message)));
    return List.copyOf(matches);
  }

  /** The names of the accessors, per type of this file. */
  private static Map<String, Set<String>> pureAccessors(final SyntaxNode root) {
    final Map<String, Set<String>> pure = new HashMap<>();
    SyntaxWalk.visits(root, Set.of(RECORD))
        .forEach(
            visit ->
                pure.merge(
                    MemberDeclarations.name(visit.node()),
                    recordAccessors(visit.node()),
                    (l, r) -> l
                )
        );
    SyntaxWalk.visits(root, Set.of(MemberDeclarations.CLASS))
        .forEach(
            visit ->
                pure.merge(ClassMembers.nameOf(visit.node()), getters(visit.node()), (l, r) -> l)
        );
    return pure;
  }

  /** The components of a record that no explicit method of the same name redefines. */
  private static Set<String> recordAccessors(final SyntaxNode record) {
    final Set<String> names = new HashSet<>();
    SyntaxWalk.descendants(record).stream()
        .filter(node -> COMPONENT.equals(node.kind()))
        .map(IgnoredPureCallCheck::lastIdentifier)
        .forEach(names::add);
    SyntaxWalk.descendants(record).stream()
        .filter(node -> MemberDeclarations.METHOD.equals(node.kind()))
        .map(MemberDeclarations::name)
        .forEach(names::remove);
    return names;
  }

  private static String lastIdentifier(final SyntaxNode node) {
    final List<SyntaxNode> ids =
        node.children().stream().filter(child -> IDENTIFIER.equals(child.kind())).toList();
    return ids.isEmpty() ? "" : SyntaxWalk.text(ids.get(ids.size() - 1));
  }

  /** The parameterless methods of a class, declared once, whose body only returns a field. */
  private static Set<String> getters(final SyntaxNode clazz) {
    final List<SyntaxNode> methods =
        ClassMembers.callableMembers(clazz).stream()
            .map(ClassMembers::declarationOf)
            .filter(declaration -> MemberDeclarations.METHOD.equals(declaration.kind()))
            .toList();
    final Set<String> names = new HashSet<>();
    methods.stream()
        .filter(method -> ClassMetrics.parameterCount(method) == 0)
        .filter(method -> FIELD_RETURN.matcher(SyntaxWalk.text(method)).find())
        .map(MemberDeclarations::name)
        .forEach(names::add);
    names.removeIf(
        name -> methods.stream().filter(m -> name.equals(MemberDeclarations.name(m))).count() > 1
    );
    return names;
  }

  private static boolean dropsAccessor(
      final SyntaxNode statement,
      final UnitTypeFacts facts,
      final Map<String,
      Set<String>> pure
  ) {
    final List<SyntaxNode> parts = statement.children();
    return parts.size() == STATEMENT_PARTS
        && EXPRESSION.equals(parts.get(0).kind())
        && facts.callTarget(parts.get(0).span()).filter(call -> isAccessor(call, pure)).isPresent();
  }

  private static boolean isAccessor(final CallTarget call, final Map<String, Set<String>> pure) {
    return call.parameters().isEmpty()
        && !call.isStatic()
        && pure
            .getOrDefault(ClassMembers.simpleName(call.declaringType().name()), Set.of())
            .contains(call.name());
  }
}
