package dev.ward.analysis.domain.swift;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.Set;

/** Whether a literal is the argument of a color initializer that names a component. */
final class SwiftColorComponents {
  private static final String ARGUMENT = "function_call_argument";
  private static final String PLAYGROUND_LITERAL = "playground_literal";
  private static final String COLOR_LITERAL = "#colorLiteral";
  private static final Set<String> UI_COLOR_LABELS =
      Set.of(
          "white",
          "alpha",
          "red",
          "displayP3Red",
          "green",
          "blue",
          "hue",
          "saturation",
          "brightness",
          "cgColor",
          "ciColor",
          "resource",
          "patternImage"
      );
  private static final Set<String> UI_COLOR_CALLEES = Set.of("UIColor", "UIColor.init");
  private static final int CALL_DEPTH = 4;

  private SwiftColorComponents() {}

  /** Whether the expression at the end of {@code path} is a color component argument. */
  static boolean isComponent(final SwiftScanPath path) {
    return uiColorArgument(path) || colorLiteralComponent(path);
  }

  private static boolean uiColorArgument(final SwiftScanPath path) {
    if (!path.isKind(1, ARGUMENT) || !path.isKind(CALL_DEPTH, "postfix_expression")) {
      return false;
    }
    final SyntaxNode call = path.ancestor(CALL_DEPTH);
    final String callee = SwiftTrees.compact(call.children().get(0));
    return UI_COLOR_LABELS.contains(label(path.ancestor(1))) && UI_COLOR_CALLEES.contains(callee);
  }

  /** A component of {@code #colorLiteral(red:green:blue:alpha:)}, whose labels are fixed. */
  private static boolean colorLiteralComponent(final SwiftScanPath path) {
    return path.isKind(1, PLAYGROUND_LITERAL)
        && COLOR_LITERAL.equals(SwiftTrees.compact(path.ancestor(1).children().get(0)));
  }

  private static String label(final SyntaxNode argument) {
    return SwiftTrees.child(argument, "label_identifier").map(SwiftTrees::compact).orElse("");
  }
}
