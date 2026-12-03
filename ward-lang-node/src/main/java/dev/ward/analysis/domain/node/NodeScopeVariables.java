package dev.ward.analysis.domain.node;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.scope.BindingFlag;
import dev.ward.analysis.domain.scope.BindingKind;
import dev.ward.analysis.domain.scope.ScopeKind;
import dev.ward.analysis.domain.scope.UnitScopes;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** Declares the variables of a script's declaration statements and loop headers. */
final class NodeScopeVariables {
  /** The keyword of a constant declaration. */
  static final String CONST = "const";

  /** The scopes a {@code var} is hoisted to. */
  static final Set<ScopeKind> HOIST_TARGETS =
      Set.of(ScopeKind.FUNCTION, ScopeKind.LAMBDA, ScopeKind.MODULE);

  private final NodeScopeWalk walk;

  NodeScopeVariables(final NodeScopeWalk walk) {
    this.walk = walk;
  }

  /** The {@code varModifier} of a statement or of its declaration list, or null. */
  static SyntaxNode modifierOf(final SyntaxNode node) {
    final List<SyntaxNode> parts = NodeFlowSyntax.parts(node);
    final SyntaxNode own = NodeFlowSyntax.firstOf(parts, "varModifier");
    if (own != null) {
      return own;
    }
    final SyntaxNode list = NodeFlowSyntax.firstOf(parts, "variableDeclarationList");
    return list == null ? null : NodeFlowSyntax.firstOf(NodeFlowSyntax.parts(list), "varModifier");
  }

  static List<SyntaxNode> declarations(final SyntaxNode statement) {
    final SyntaxNode list =
        "variableDeclarationList".equals(statement.kind())
            ? statement
            : NodeFlowSyntax.firstOf(NodeFlowSyntax.parts(statement), "variableDeclarationList");
    return list == null
        ? List.of()
        : NodeFlowSyntax.allOf(NodeFlowSyntax.parts(list), "variableDeclaration");
  }

  /** Visits what follows the target; the type parameters of a generic arrow are scoped to it. */
  private void visitInitializer(final SyntaxNode declaration, final List<SyntaxNode> parts) {
    final boolean generic = NodeFlowSyntax.firstOf(parts, "typeParameters") != null;
    if (generic) {
      walk.builder.open(ScopeKind.FUNCTION, declaration.span());
    }
    parts.stream().skip(1).forEach(walk::visit);
    if (generic) {
      walk.builder.close();
    }
  }

  /** Declares the target of one declarator under the keyword's rules, then visits the rest. */
  void declareVariable(final SyntaxNode declaration, final String keyword, final boolean loop) {
    final List<SyntaxNode> parts = NodeFlowSyntax.parts(declaration);
    final boolean isVar = "var".equals(keyword);
    final int scope = isVar ? walk.builder.nearest(HOIST_TARGETS) : walk.builder.current();
    final Set<BindingFlag> flags = EnumSet.noneOf(BindingFlag.class);
    flags.add(isVar ? BindingFlag.HOISTED : BindingFlag.LEXICAL);
    if (CONST.equals(keyword)) {
      flags.add(BindingFlag.CONST);
    }
    if (walk.exporting && scope == UnitScopes.MODULE_ID) {
      flags.add(BindingFlag.EXPORTED);
    }
    visitInitializer(declaration, parts);
    walk.names.declare(
        parts.get(0),
        scope,
        CONST.equals(keyword) ? BindingKind.CONSTANT : BindingKind.VARIABLE,
        flags,
        loop
    );
  }
}
