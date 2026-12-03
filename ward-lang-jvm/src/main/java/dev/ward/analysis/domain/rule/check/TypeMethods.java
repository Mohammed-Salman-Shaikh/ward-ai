package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Reads the methods a class, enum or record declares directly in its body. */
final class TypeMethods {
  /** The kinds of the declarations that have a body of members. */
  static final Set<String> TYPES =
      Set.of("classDeclaration", "enumDeclaration", "recordDeclaration");

  private static final String METHOD = "methodDeclaration";
  private static final String DECLARATION = "classBodyDeclaration";
  private static final String IDENTIFIER = "identifier";
  private static final String PARAMETERS = "formalParameters";
  private static final String PARAMETER = "formalParameter";
  private static final String TYPE = "typeType";
  private static final String ANNOTATION = "annotation";
  private static final String VARARGS = "...";
  private static final String VARARGS_TOKEN = "'...'";
  private static final Set<String> OBJECT = Set.of("Object", "java.lang.Object");
  private static final Set<String> MEMBER_CONTAINERS =
      Set.of("classBody", "classBodyDeclaration", "memberDeclaration", "enumBodyDeclarations");

  private TypeMethods() {}

  /**
   * A method declared directly in a type's body, with the declaration that holds it. The
   * declaration starts at the method's modifiers and annotations.
   */
  record Member(SyntaxNode declaration, SyntaxNode method) {}

  /** Returns the methods declared directly in the body of {@code type}, in source order. */
  static List<Member> of(final SyntaxNode type) {
    final List<Member> members = new ArrayList<>();
    collect(type, null, members);
    return members;
  }

  /** Returns the name node of {@code method}, if it has one. */
  static Optional<SyntaxNode> identifier(final SyntaxNode method) {
    return child(method, IDENTIFIER);
  }

  /** Returns the name of {@code method}, or an empty string if it has none. */
  static String name(final SyntaxNode method) {
    return identifier(method).map(SyntaxWalk::text).orElse("");
  }

  /**
   * Returns the declared type of each parameter of {@code method}, as written without annotations,
   * so {@code @Nullable Object} and {@code java.lang.@Nullable Object} read as {@code Object} and
   * {@code java.lang.Object}. A variable-arity parameter ends with {@code ...}.
   */
  static List<String> parameterTypes(final SyntaxNode method) {
    final List<String> types = new ArrayList<>();
    child(method, PARAMETERS)
        .ifPresent(
            list -> {
              for (final SyntaxWalk.Visit visit : SyntaxWalk.visits(list, Set.of(PARAMETER))) {
                child(visit.node(), TYPE)
                    .map(type -> typeText(type) + (isVarargs(visit.node()) ? VARARGS : ""))
                    .ifPresent(types::add);
              }
            }
        );
    return types;
  }

  /** Returns the text of a type node without the annotations written inside it. */
  static String typeText(final SyntaxNode type) {
    final StringBuilder text = new StringBuilder();
    appendWithoutAnnotations(type, text);
    return text.toString();
  }

  private static void appendWithoutAnnotations(final SyntaxNode node, final StringBuilder text) {
    if (ANNOTATION.equals(node.kind())) {
      return;
    }
    if (node.children().isEmpty()) {
      text.append(node.fields().get("text"));
    }
    node.children().forEach(child -> appendWithoutAnnotations(child, text));
  }

  private static boolean isVarargs(final SyntaxNode parameter) {
    return parameter.children().stream().anyMatch(part -> VARARGS_TOKEN.equals(part.kind()));
  }

  /** Tells whether a parameter type is {@code Object}, written with or without its package. */
  static boolean isObject(final String type) {
    return OBJECT.contains(type);
  }

  private static void collect(
      final SyntaxNode node,
      final SyntaxNode declaration,
      final List<Member> members
  ) {
    final SyntaxNode scope = DECLARATION.equals(node.kind()) ? node : declaration;
    for (final SyntaxNode child : node.children()) {
      if (METHOD.equals(child.kind())) {
        members.add(new Member(scope, child));
      } else if (MEMBER_CONTAINERS.contains(child.kind())) {
        collect(child, scope, members);
      }
    }
  }

  private static Optional<SyntaxNode> child(final SyntaxNode node, final String kind) {
    return node.children().stream().filter(c -> kind.equals(c.kind())).findFirst();
  }
}
