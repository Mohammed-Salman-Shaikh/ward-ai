package dev.ward.analysis.domain.node;

import dev.ward.analysis.domain.ir.AccessKind;
import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.ir.VariableAccess;
import java.util.ArrayList;
import java.util.List;

/** The accesses of the names that a loop header, a catch clause and a function signature bind. */
final class NodeBindingAccesses {
  private final NodeScopes scopes;

  NodeBindingAccesses(final NodeScopes scopes) {
    this.scopes = scopes;
  }

  /**
   * Writes the names a for-in or for-of binding declares. The loop assigns them on every iteration,
   * so each is a write at its declaration.
   *
   * @param binding the binding node of the loop header
   * @return one write per bound name
   */
  List<VariableAccess> loopBinding(final SyntaxNode binding) {
    final List<VariableAccess> found = new ArrayList<>();
    for (final SyntaxNode name : NodeBindings.bindings(binding)) {
      scopes.access(AccessKind.WRITE, name, name.span(), found);
    }
    return found;
  }

  /**
   * Declares the names of a catch parameter and writes them: the exception is their initial value.
   * A catch without a binding declares nothing.
   *
   * @param parameter the identifier or pattern of the catch parameter, or null
   * @return the declarations and the writes
   */
  List<VariableAccess> catchParameter(final SyntaxNode parameter) {
    final List<VariableAccess> found = new ArrayList<>();
    if (parameter != null) {
      for (final SyntaxNode name : NodeBindings.bindings(parameter)) {
        found.add(scopes.declare(name, AccessKind.DECLARE));
        scopes.access(AccessKind.WRITE, name, name.span(), found);
      }
    }
    return found;
  }

  /** Declares the parameters of a function and returns their entry accesses, in source order. */
  List<VariableAccess> parameters(final SyntaxNode function) {
    final List<VariableAccess> found = new ArrayList<>();
    final SyntaxNode list = function == null ? null : NodeBindings.parameterList(function);
    if (list != null) {
      for (final SyntaxNode leaf : NodeBindings.bindings(list)) {
        found.add(scopes.declare(leaf, AccessKind.PARAMETER));
      }
    }
    return found;
  }
}
