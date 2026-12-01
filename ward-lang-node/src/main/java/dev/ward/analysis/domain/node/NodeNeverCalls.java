package dev.ward.analysis.domain.node;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Finds the calls that never return: a bare call statement of a function that the file declares
 * with the return type {@code never}, as a function declaration or as a constant holding an arrow
 * function. The call ends the path as a {@code throw} does. A function of another file is not seen
 * here, and a method is not looked up.
 */
final class NodeNeverCalls {
  private static final String NEVER = ":never";
  private static final String CALL_ARGUMENTS = "arguments";
  private static final String FUNCTION = "functionDeclaration";
  private static final String VARIABLE = "variableDeclaration";
  private static final String ARROW = "arrowFunctionDeclaration";
  private static final String TYPE_ANNOTATION = "typeAnnotation";
  private static final String CALL_SIGNATURE = "callSignature";
  private static final Set<String> OPAQUE = Set.of("block", "classDeclaration");
  private static final Pattern NAME = Pattern.compile("[A-Za-z_$][\\w$]*");
  private static final int CALL_PARTS = 2;

  private NodeNeverCalls() {}

  /** The names of the functions declared in the file, outside any block, that return {@code never}. */
  static Set<String> declared(final SyntaxNode tree) {
    final Set<String> names = new HashSet<>();
    collect(tree, names);
    return names;
  }

  /** Tells whether an expression statement is a call of one of the {@code names}. */
  static boolean isNeverCall(final SyntaxNode statement, final Set<String> names) {
    if (names.isEmpty()) {
      return false;
    }
    final List<SyntaxNode> expressions = NodeFlowSyntax.parts(statement);
    if (expressions.isEmpty()) {
      return false;
    }
    final List<SyntaxNode> call = NodeFlowSyntax.parts(NodeFlowSyntax.unwrap(expressions.get(0)));
    return call.size() == CALL_PARTS
        && CALL_ARGUMENTS.equals(call.get(1).kind())
        && names.contains(NodeFlowSyntax.text(call.get(0)))
        && NAME.matcher(NodeFlowSyntax.text(call.get(0))).matches();
  }

  private static void collect(final SyntaxNode node, final Set<String> names) {
    if (FUNCTION.equals(node.kind())) {
      if (returnsNever(NodeFlowSyntax.firstOf(NodeFlowSyntax.parts(node), CALL_SIGNATURE))) {
        addName(NodeFlowSyntax.firstOf(NodeFlowSyntax.parts(node), "identifier"), names);
      }
      return;
    }
    if (VARIABLE.equals(node.kind())) {
      final SyntaxNode arrow = firstArrow(node);
      if (arrow != null && returnsNever(arrow)) {
        addName(NodeFlowSyntax.firstIdentifier(node), names);
      }
      return;
    }
    if (OPAQUE.contains(node.kind())) {
      return;
    }
    for (final SyntaxNode child : node.children()) {
      collect(child, names);
    }
  }

  private static boolean returnsNever(final SyntaxNode signature) {
    if (signature == null) {
      return false;
    }
    final SyntaxNode annotation =
        NodeFlowSyntax.firstOf(NodeFlowSyntax.parts(signature), TYPE_ANNOTATION);
    return annotation != null && NEVER.equals(NodeFlowSyntax.text(annotation));
  }

  /** The arrow function that is the whole initializer of a variable, or null. */
  private static SyntaxNode firstArrow(final SyntaxNode variable) {
    final List<SyntaxNode> parts = NodeFlowSyntax.parts(variable);
    SyntaxNode node = parts.isEmpty() ? null : parts.get(parts.size() - 1);
    while (node != null && !ARROW.equals(node.kind())) {
      final List<SyntaxNode> inner = NodeFlowSyntax.parts(node);
      node = inner.size() == 1 ? inner.get(0) : null;
    }
    return node;
  }

  private static void addName(final SyntaxNode identifier, final Set<String> names) {
    if (identifier != null) {
      names.add(NodeFlowSyntax.text(identifier));
    }
  }
}
