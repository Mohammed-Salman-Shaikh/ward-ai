package dev.ward.analysis.domain.node;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Finds the calls that never return: a bare call statement of a function that the file declares
 * with the return type {@code never}, as a function declaration or as a constant holding an arrow
 * function, or of one that another file of the project declares so and this file imports by name or
 * as a module. The call ends the path as a {@code throw} does. A method is not looked up.
 *
 * @param local the names of the functions of the file that return {@code never}
 * @param project the {@code module.name} of the functions of the project's files that return {@code
 *     never}, with the module as {@link NodeModuleNames} names it
 */
record NodeNeverCalls(Set<String> local, Set<String> project) {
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
  private static final String DOT = ".";

  /** Copies the sets. */
  NodeNeverCalls {
    local = Set.copyOf(local);
    project = Set.copyOf(project);
  }

  /** The calls of a file whose never-returning functions are those of {@code tree} and the project. */
  static NodeNeverCalls of(final SyntaxNode tree, final Set<String> project) {
    return new NodeNeverCalls(declared(tree), project);
  }

  /** The names of the functions declared in the file, outside any block, that return {@code never}. */
  static Set<String> declared(final SyntaxNode tree) {
    final Set<String> names = new HashSet<>();
    collect(tree, names);
    return names;
  }

  /** Tells whether an expression statement is a call of a function that never returns. */
  boolean isNeverCall(final SyntaxNode statement, final NodeImports imports) {
    if (local.isEmpty() && project.isEmpty()) {
      return false;
    }
    final List<SyntaxNode> expressions = NodeFlowSyntax.parts(statement);
    if (expressions.isEmpty()) {
      return false;
    }
    final List<SyntaxNode> call = NodeFlowSyntax.parts(NodeFlowSyntax.unwrap(expressions.get(0)));
    return call.size() == CALL_PARTS
        && CALL_ARGUMENTS.equals(call.get(1).kind())
        && callsNever(NodeFlowSyntax.text(call.get(0)), imports);
  }

  /** Whether {@code callee} is a function of the file, or an import, that never returns. */
  private boolean callsNever(final String callee, final NodeImports imports) {
    return NAME.matcher(callee).matches()
        ? namedNever(callee, imports)
        : memberNever(callee, imports);
  }

  private boolean namedNever(final String callee, final NodeImports imports) {
    final String imported = imports.typeOf(callee);
    return local.contains(callee) || imported != null && project.contains(imported);
  }

  /** Whether {@code receiver.member} calls a never-returning function of a module of the project. */
  private boolean memberNever(final String callee, final NodeImports imports) {
    final int dot = callee.indexOf(DOT);
    if (dot < 0) {
      return false;
    }
    final String receiver = callee.substring(0, dot);
    final String member = callee.substring(dot + 1);
    return NAME.matcher(member).matches()
        && imports.isProjectModule(receiver)
        && imports
            .moduleOf(receiver)
            .map(module -> project.contains(module + DOT + member))
            .orElse(false);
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
