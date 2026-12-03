package dev.ward.analysis.domain.node;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.scope.BindingFlag;
import dev.ward.analysis.domain.scope.BindingKind;
import dev.ward.analysis.domain.scope.ScopeKind;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** Handles the loops, variable declarations and catch clauses of a script. */
final class NodeScopeStatements {
  private static final String SINGLE = "singleExpression";
  private static final String IDENTIFIER = "identifier";
  private static final String ASSIGNABLE = "assignable";
  private static final String OBJECT_LITERAL = "objectLiteral";
  private static final String ARRAY_LITERAL = "arrayLiteral";

  private static final Set<String> DECLARATION_KEYWORDS = Set.of(
      NodeScopeVariables.CONST,
      "let",
      "var"
  );
  private static final int INDEX_ACCESS = 4;

  private final NodeScopeWalk walk;
  private final NodeScopeVariables variables;

  NodeScopeStatements(final NodeScopeWalk walk) {
    this.walk = walk;
    this.variables = new NodeScopeVariables(walk);
  }

  /**
   * A loop has a scope for its header; {@code for (x of y)} without a declaration writes {@code x}.
   */
  void loop(final SyntaxNode node) {
    walk.builder.open(ScopeKind.BLOCK, node.span());
    final List<SyntaxNode> parts = NodeFlowSyntax.parts(node);
    for (int index = 0; index < parts.size(); index++) {
      final String token = NodeFlowSyntax.text(parts.get(index));
      final boolean iterates = "in".equals(token) || "of".equals(token);
      if (iterates && index > 0 && SINGLE.equals(parts.get(index - 1).kind())) {
        iteratedTarget(parts.get(index - 1));
      } else if (!(index + 1 < parts.size()
          && isIterator(parts.get(index + 1))
          && SINGLE.equals(parts.get(index).kind()))) {
        walk.visit(parts.get(index));
      }
    }
    walk.builder.close();
  }

  /**
   * The target of {@code for (... of ...)} written as an expression. The grammar reads {@code
   * const [a, b]} as an index access on a name {@code const}, so that form declares the names
   * between the brackets; any other target is written to.
   */
  private void iteratedTarget(final SyntaxNode target) {
    final List<SyntaxNode> parts = NodeFlowSyntax.parts(target);
    final String keyword = parts.isEmpty() ? "" : NodeFlowSyntax.text(parts.get(0));
    if (parts.size() == INDEX_ACCESS
        && DECLARATION_KEYWORDS.contains(keyword)
        && "[".equals(NodeFlowSyntax.text(parts.get(1)))) {
      final boolean isVar = "var".equals(keyword);
      final Set<BindingFlag> flags = EnumSet.of(isVar ? BindingFlag.HOISTED : BindingFlag.LEXICAL);
      if (NodeScopeVariables.CONST.equals(keyword)) {
        flags.add(BindingFlag.CONST);
      }
      walk.names.declare(
          parts.get(2),
          isVar ? walk.builder.nearest(NodeScopeVariables.HOIST_TARGETS) : walk.builder.current(),
          NodeScopeVariables.CONST.equals(keyword) ? BindingKind.CONSTANT : BindingKind.VARIABLE,
          flags,
          true
      );
    } else {
      walk.names.target(target, false);
    }
  }

  static boolean isIterator(final SyntaxNode part) {
    return "in".equals(NodeFlowSyntax.text(part)) || "of".equals(NodeFlowSyntax.text(part));
  }

  void withStatement(final SyntaxNode node) {
    walk.builder.markOpen(walk.builder.current());
    walk.generic(node);
  }

  void catchClause(final SyntaxNode node) {
    walk.builder.open(ScopeKind.BLOCK, node.span());
    for (final SyntaxNode part : NodeFlowSyntax.parts(node)) {
      if (isCatchParameter(part)) {
        walk.names.declare(part, walk.builder.current(), BindingKind.PARAMETER, Set.of(), false);
      } else {
        walk.visit(part);
      }
    }
    walk.builder.close();
  }

  /** A catch parameter is a name or a destructuring pattern, which declares the names it binds. */
  private static boolean isCatchParameter(final SyntaxNode part) {
    return ASSIGNABLE.equals(part.kind())
        || IDENTIFIER.equals(part.kind())
        || OBJECT_LITERAL.equals(part.kind())
        || ARRAY_LITERAL.equals(part.kind());
  }

  void variableStatement(final SyntaxNode node) {
    final SyntaxNode modifier = NodeScopeVariables.modifierOf(node);
    if (modifier == null) {
      walk.expressions.undeclared(node);
      return;
    }
    final String keyword = NodeFlowSyntax.text(modifier);
    for (final SyntaxNode declaration : NodeScopeVariables.declarations(node)) {
      variables.declareVariable(declaration, keyword, false);
    }
  }

  /** A {@code using} or {@code await using} declaration binds its names like a {@code const}. */
  void usingDeclaration(final SyntaxNode node) {
    for (final SyntaxNode declaration : NodeScopeVariables.declarations(node)) {
      variables.declareVariable(declaration, NodeScopeVariables.CONST, false);
    }
  }

  void loopDeclaration(final SyntaxNode node) {
    final SyntaxNode modifier = NodeScopeVariables.modifierOf(node);
    final String keyword = modifier == null ? "let" : NodeFlowSyntax.text(modifier);
    NodeFlowSyntax.allOf(NodeFlowSyntax.parts(node), "variableDeclaration")
        .forEach(declaration -> variables.declareVariable(declaration, keyword, true));
  }
}
