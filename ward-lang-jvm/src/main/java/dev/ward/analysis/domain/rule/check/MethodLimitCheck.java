package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Reports each class or interface that declares more methods than the limit. A getter, setter or
 * is-method with
 * at most one statement is not counted, as PMD's too-many-methods does.
 */
public final class MethodLimitCheck implements UnitCheck {
  private static final String INTERFACE = "interfaceDeclaration";
  private static final String INTERFACE_BODY = "interfaceBody";
  private static final String INTERFACE_MEMBER = "interfaceBodyDeclaration";
  private static final String INTERFACE_METHOD_BODY = "interfaceCommonBodyDeclaration";
  private static final String BLOCK = "block";
  private static final String BLOCK_STATEMENT = "blockStatement";
  private static final List<String> ACCESSOR_PREFIXES = List.of("get", "set", "is");
  private static final int TRIVIAL_STATEMENTS = 1;

  private final int max;
  private final String message;

  /**
   * Creates the check.
   *
   * @param max the largest number of counted methods a class may declare
   * @param message the message; {@code {value}} and {@code {max}} are filled in
   */
  public MethodLimitCheck(final int max, final String message) {
    this.max = CheckSupport.nonNegative(max, "max");
    this.message = Objects.requireNonNull(message, "message");
  }

  @Override
  public List<RuleMatch> check(final SyntaxNode root, final SourceFile file) {
    return SyntaxWalk.visits(root, Set.of(MemberDeclarations.CLASS, INTERFACE)).stream()
        .map(SyntaxWalk.Visit::node)
        .flatMap(clazz -> reportOf(clazz).stream())
        .toList();
  }

  private List<RuleMatch> reportOf(final SyntaxNode clazz) {
    final long count = methods(clazz).filter(method -> !isAccessor(method)).count();
    if (count <= max) {
      return List.of();
    }
    return List.of(
        CheckSupport.at(
            clazz.span(),
            CheckSupport.fill(message, String.valueOf(count), String.valueOf(max))
        )
    );
  }

  private static Stream<SyntaxNode> methods(final SyntaxNode type) {
    if (INTERFACE.equals(type.kind())) {
      return interfaceMethods(type);
    }
    return MemberDeclarations.body(type).stream()
        .flatMap(body -> MemberDeclarations.members(body).stream())
        .map(MemberDeclarations::declaration)
        .flatMap(Optional::stream)
        .filter(declaration -> MemberDeclarations.METHOD.equals(declaration.kind()));
  }

  /** The nodes that carry the name and the body of each method of an interface. */
  private static Stream<SyntaxNode> interfaceMethods(final SyntaxNode type) {
    return children(type, INTERFACE_BODY)
        .flatMap(body -> children(body, INTERFACE_MEMBER))
        .flatMap(member -> member.children().stream())
        .flatMap(wrapper -> wrapper.children().stream())
        .flatMap(method -> Stream.concat(Stream.of(method), method.children().stream()))
        .filter(node -> INTERFACE_METHOD_BODY.equals(node.kind()));
  }

  private static Stream<SyntaxNode> children(final SyntaxNode node, final String kind) {
    return node.children().stream().filter(child -> kind.equals(child.kind()));
  }

  private static boolean isAccessor(final SyntaxNode method) {
    final String name = MemberDeclarations.name(method);
    return ACCESSOR_PREFIXES.stream().anyMatch(name::startsWith)
        && statementCount(method) <= TRIVIAL_STATEMENTS;
  }

  private static long statementCount(final SyntaxNode method) {
    return SyntaxWalk.firstDescendant(method, BLOCK, Set.of()).stream()
        .flatMap(block -> block.children().stream())
        .filter(child -> BLOCK_STATEMENT.equals(child.kind()))
        .count();
  }
}
