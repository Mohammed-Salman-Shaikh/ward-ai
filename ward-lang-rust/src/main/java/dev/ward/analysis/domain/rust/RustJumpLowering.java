package dev.ward.analysis.domain.rust;

import dev.ward.analysis.domain.ir.ControlFlowBuilder;
import dev.ward.analysis.domain.ir.FlowEdgeKind;
import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.List;
import java.util.Set;

/**
 * Lowers {@code return}, {@code break} and {@code continue}, the early exit of {@code ?}, and a
 * call that never returns, which ends the flow like {@code return}. Every other expression is one
 * step. shortcut: only the diverging macros of the standard library, {@code std::process::exit} and
 * {@code abort} by full or {@code process::} path, and functions of the same file declared {@code
 * -> !} are known; a method or another crate's {@code -> !} function needs type facts.
 */
final class RustJumpLowering {
  private static final String LABEL = "LIFETIME_OR_LABEL";

  private static final Set<String> DIVERGING_MACROS =
      Set.of("panic", "unreachable", "todo", "unimplemented");
  private static final Set<String> DIVERGING_PATHS =
      Set.of(
          "std::process::exit",
          "std::process::abort",
          "::std::process::exit",
          "::std::process::abort",
          "process::exit",
          "process::abort"
      );
  private static final Set<String> STD_ROOTS = Set.of("std::", "core::", "::std::", "::core::");
  private static final String MACRO = "macroInvocation";
  private static final String PATH = "simplePath";
  private static final String OPEN_PAREN = "'('";
  private static final int CALL_PARTS = 3;

  private final ControlFlowBuilder flow;
  private final Set<String> neverFunctions;

  /**
   * Creates the lowering of the jumps of one body.
   *
   * @param flow the builder of the body
   * @param neverFunctions the names of the functions of the file that return {@code !}
   */
  RustJumpLowering(final ControlFlowBuilder flow, final Set<String> neverFunctions) {
    this.flow = flow;
    this.neverFunctions = Set.copyOf(neverFunctions);
  }

  /** Lowers a macro statement such as {@code panic!("x");}, which ends the flow if it diverges. */
  void macroStatement(final SyntaxNode step, final SyntaxNode macro) {
    flow.add(step, false);
    if (macro != null && divergingMacro(macro)) {
      flow.tries().returnFrom();
    }
  }

  /** Lowers an expression that is a statement, a tail or an arm and holds no block structure. */
  void jumpOrStep(final SyntaxNode node) {
    final SyntaxNode first = node.children().get(0);
    flow.add(node, false);
    if (RustTrees.isToken(first, RustKinds.RETURN)) {
      flow.tries().returnFrom();
    } else if (RustTrees.isToken(first, RustKinds.BREAK)) {
      flow.jumps().breakTo(label(node));
    } else if (RustTrees.isToken(first, RustKinds.CONTINUE)) {
      flow.jumps().continueTo(label(node));
    } else if (diverges(first, node)) {
      flow.tries().returnFrom();
    } else {
      propagates(node);
    }
  }

  private boolean diverges(final SyntaxNode first, final SyntaxNode node) {
    if (MACRO.equals(first.kind())) {
      return divergingMacro(first);
    }
    final List<SyntaxNode> parts = node.children();
    return RustKinds.EXPRESSION.equals(first.kind())
        && parts.size() >= CALL_PARTS
        && RustTrees.isToken(parts.get(1), OPEN_PAREN)
        && divergingCallee(RustTrees.text(first));
  }

  private boolean divergingCallee(final String callee) {
    return DIVERGING_PATHS.contains(callee) || neverFunctions.contains(callee);
  }

  private static boolean divergingMacro(final SyntaxNode macro) {
    final SyntaxNode path = RustTrees.child(macro, PATH);
    if (path == null) {
      return false;
    }
    final String written = RustTrees.text(path);
    final String bare =
        STD_ROOTS.stream()
            .filter(written::startsWith)
            .findFirst()
            .map(root -> written.substring(root.length()))
            .orElse(written);
    return DIVERGING_MACROS.contains(bare);
  }

  private static String label(final SyntaxNode node) {
    final SyntaxNode label = RustTrees.child(node, LABEL);
    return label == null ? null : RustTrees.text(label);
  }

  /** A {@code ?} in the step may leave the body, so the step also reaches the exit. */
  void propagates(final SyntaxNode node) {
    if (node != null && hasQuestion(node)) {
      flow.edge(flow.current(), ControlFlowBuilder.EXIT, FlowEdgeKind.NORMAL);
    }
  }

  private static boolean hasQuestion(final SyntaxNode node) {
    if ("closureExpression".equals(node.kind()) || "asyncBlockExpression".equals(node.kind())) {
      return false;
    }
    final List<SyntaxNode> parts = node.children();
    final boolean here =
        RustKinds.EXPRESSION.equals(node.kind())
            && !parts.isEmpty()
            && RustTrees.isToken(parts.get(parts.size() - 1), RustKinds.QUESTION);
    return here || parts.stream().anyMatch(RustJumpLowering::hasQuestion);
  }
}
