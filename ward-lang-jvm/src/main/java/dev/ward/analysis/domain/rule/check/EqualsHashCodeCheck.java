package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Reports a class, enum or record that declares {@code equals(Object)} without {@code hashCode()},
 * or the other way round. Only the methods declared directly in the type's body count, and an
 * annotation on the parameter, as in {@code equals(@Nullable Object)}, does not hide the type. The
 * finding is at the method, or at the type when it is built to report there.
 */
public final class EqualsHashCodeCheck implements UnitCheck {
  private static final String EQUALS = "equals";
  private static final String HASH_CODE = "hashCode";

  private final Set<String> kinds;
  private final boolean atType;
  private final String message;

  /**
   * Creates the check.
   *
   * @param message the message at the method that is declared without its counterpart
   */
  public EqualsHashCodeCheck(final String message) {
    this(TypeMethods.TYPES, false, message);
  }

  /**
   * Creates the check for some kinds of type.
   *
   * @param kinds the kinds of the declarations to check, such as {@code classDeclaration}; empty
   *     for every class, enum and record
   * @param atType whether the finding is at the type instead of at the method
   * @param message the message at the type, or at the method that is declared without its
   *     counterpart
   */
  public EqualsHashCodeCheck(final Set<String> kinds, final boolean atType, final String message) {
    this.kinds = kinds.isEmpty() ? TypeMethods.TYPES : Set.copyOf(kinds);
    this.atType = atType;
    this.message = Objects.requireNonNull(message, "message");
  }

  @Override
  public List<RuleMatch> check(final SyntaxNode root, final SourceFile file) {
    final List<RuleMatch> matches = new ArrayList<>();
    for (final SyntaxWalk.Visit visit : SyntaxWalk.visits(root, kinds)) {
      final List<TypeMethods.Member> members = TypeMethods.of(visit.node());
      final Optional<TypeMethods.Member> equals = find(members, EQUALS, true);
      final Optional<TypeMethods.Member> hashCode = find(members, HASH_CODE, false);
      final boolean lonely = equals.isPresent() != hashCode.isPresent();
      if (lonely && atType) {
        matches.add(CheckSupport.at(visit.node().span(), message));
      } else if (lonely) {
        equals.or(() -> hashCode).ifPresent(m -> matches.add(at(m)));
      }
    }
    return List.copyOf(matches);
  }

  private RuleMatch at(final TypeMethods.Member member) {
    return CheckSupport.at(member.declaration().span(), message);
  }

  private static Optional<TypeMethods.Member> find(
      final List<TypeMethods.Member> members,
      final String name,
      final boolean withObject
  ) {
    return members.stream()
        .filter(m -> name.equals(TypeMethods.name(m.method())))
        .filter(m -> matchesParameters(m.method(), withObject))
        .findFirst();
  }

  private static boolean matchesParameters(final SyntaxNode method, final boolean withObject) {
    final List<String> types = TypeMethods.parameterTypes(method);
    return withObject ? types.size() == 1 && TypeMethods.isObject(types.get(0)) : types.isEmpty();
  }
}
