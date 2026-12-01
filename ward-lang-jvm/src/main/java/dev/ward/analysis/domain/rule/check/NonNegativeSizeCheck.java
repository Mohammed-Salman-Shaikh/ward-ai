package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.FactNeed;
import dev.ward.analysis.domain.rule.FlowView;
import dev.ward.analysis.domain.rule.RuleMatch;
import dev.ward.analysis.domain.rule.ScopeView;
import dev.ward.analysis.domain.types.FactKind;
import dev.ward.analysis.domain.types.TypeRef;
import dev.ward.analysis.domain.types.UnitTypeFacts;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Reports a comparison of the size of a collection, map or character sequence with zero that has
 * one fixed answer, because a size is never negative: {@code size>=0} and {@code 0<=size} are always
 * true, {@code size<0} and {@code 0>size} always false. The size is a call of {@code size()} or
 * {@code length()} on a receiver that is, or has an ancestor in, the given types; with {@code
 * arrayLength} also the {@code length} of an array. The same call on any other type, such as the
 * element of an annotation or a record component, is not read as a size. It reports nothing when
 * the type of the receiver is unknown.
 */
public final class NonNegativeSizeCheck implements RuleCheck {
  private static final String EXPRESSION = "expression";
  private static final String METHOD_CALL = "methodCall";
  private static final String IDENTIFIER = "identifier";
  private static final String ARGUMENTS = "arguments";
  private static final String DOT = "'.'";
  private static final String LENGTH = "length";
  private static final String ZERO = "0";
  private static final String SIZE = "size";
  private static final Set<String> SIZE_CALLS = Set.of(SIZE, LENGTH);
  private static final Map<String, String> OPERATORS =
      Map.of("'>='", ">=", "'<'", "<", "'>'", ">", "'<='", "<=");
  private static final int OPERANDS = 3;
  private static final int RIGHT = 2;
  private static final int CALL_PARTS = 2;
  private static final int NO_ARGUMENTS = 2;
  private static final FactNeed NEED =
      new FactNeed(Set.of(EXPRESSION), Set.of(FactKind.TYPE, FactKind.MEMBERS));

  private final Set<String> types;
  private final Set<String> comparisons;
  private final boolean arrayLength;
  private final String message;

  /**
   * Creates the check.
   *
   * @param types qualified names of the types whose sizes are never negative
   * @param comparisons the comparisons to report, among {@code size>=0}, {@code size<0}, {@code
   *     0>size} and {@code 0<=size}
   * @param arrayLength whether the {@code length} of an array is also a size
   * @param message the message reported at the comparison; {@code {value}} is its text
   */
  public NonNegativeSizeCheck(
      final Set<String> types,
      final Set<String> comparisons,
      final boolean arrayLength,
      final String message
  ) {
    this.types = Set.copyOf(types);
    this.comparisons = Set.copyOf(comparisons);
    this.arrayLength = arrayLength;
    this.message = Objects.requireNonNull(message, "message");
  }

  @Override
  public FactNeed needs() {
    return NEED;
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
    final List<RuleMatch> matches = new ArrayList<>();
    for (final SyntaxWalk.Visit visit : SyntaxWalk.visits(root, Set.of(EXPRESSION))) {
      final SyntaxNode comparison = visit.node();
      if (reported(comparison, facts)) {
        matches.add(
            CheckSupport.at(
                comparison.span(),
                CheckSupport.fill(message, SyntaxWalk.text(comparison), "")
            )
        );
      }
    }
    return List.copyOf(matches);
  }

  private boolean reported(final SyntaxNode comparison, final UnitTypeFacts facts) {
    final List<SyntaxNode> parts = comparison.children();
    if (parts.size() != OPERANDS || !OPERATORS.containsKey(parts.get(1).kind())) {
      return false;
    }
    final String operator = OPERATORS.get(parts.get(1).kind());
    return sizeOperand(parts.get(0), parts.get(RIGHT), operator)
        .filter(size -> isSize(size, facts))
        .isPresent();
  }

  /** Returns the operand that is compared with zero, if the comparison is one to report. */
  private Optional<SyntaxNode> sizeOperand(
      final SyntaxNode left,
      final SyntaxNode right,
      final String operator
  ) {
    if (ZERO.equals(SyntaxWalk.text(right))) {
      return Optional.of(left).filter(size -> comparisons.contains(SIZE + operator + ZERO));
    }
    if (ZERO.equals(SyntaxWalk.text(left))) {
      return Optional.of(right).filter(size -> comparisons.contains(ZERO + operator + SIZE));
    }
    return Optional.empty();
  }

  private boolean isSize(final SyntaxNode operand, final UnitTypeFacts facts) {
    final List<SyntaxNode> parts = operand.children();
    if (parts.size() != OPERANDS
        || !EXPRESSION.equals(operand.kind())
        || !EXPRESSION.equals(parts.get(0).kind())
        || !DOT.equals(parts.get(1).kind())) {
      return false;
    }
    final SyntaxNode member = parts.get(RIGHT);
    if (IDENTIFIER.equals(member.kind())) {
      return arrayLength && LENGTH.equals(SyntaxWalk.text(member)) && isArray(parts.get(0), facts);
    }
    return METHOD_CALL.equals(member.kind())
        && isSizeCall(member)
        && isSized(parts.get(0), facts);
  }

  private static boolean isSizeCall(final SyntaxNode call) {
    final List<SyntaxNode> parts = call.children();
    return parts.size() == CALL_PARTS
        && IDENTIFIER.equals(parts.get(0).kind())
        && SIZE_CALLS.contains(SyntaxWalk.text(parts.get(0)))
        && ARGUMENTS.equals(parts.get(1).kind())
        && parts.get(1).children().size() == NO_ARGUMENTS;
  }

  private static boolean isArray(final SyntaxNode receiver, final UnitTypeFacts facts) {
    return facts.typeOf(receiver.span()).filter(type -> type.arrayDepth() > 0).isPresent();
  }

  private boolean isSized(final SyntaxNode receiver, final UnitTypeFacts facts) {
    return facts.typeOf(receiver.span())
        .filter(type -> type.arrayDepth() == 0 && !type.primitive())
        .filter(type -> types.contains(type.name()) || hasAncestor(receiver, facts))
        .isPresent();
  }

  private boolean hasAncestor(final SyntaxNode receiver, final UnitTypeFacts facts) {
    return facts.membersOf(receiver.span())
        .map(
            members ->
                members.ancestors().stream().map(TypeRef::name).anyMatch(types::contains)
        )
        .orElse(false);
  }
}
