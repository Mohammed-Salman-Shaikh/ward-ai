package dev.ward.analysis.frontend.antlr;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.List;
import org.antlr.v4.runtime.Parser;
import org.antlr.v4.runtime.ParserRuleContext;

/**
 * Lets a language change the children of a rule node after they are mapped. The Rust frontend uses
 * it to show the expressions inside the tokens of a macro call.
 */
@FunctionalInterface
interface ChildRewriter {
  /** Keeps the children as they are. */
  ChildRewriter NONE = (context, parser, children) -> children;

  /**
   * Returns the children of the node of {@code context}.
   *
   * @param context the rule context being mapped
   * @param parser the parser that produced it
   * @param children the mapped children, with the comments between them
   * @return the children to use, in source order
   */
  List<SyntaxNode> rewrite(ParserRuleContext context, Parser parser, List<SyntaxNode> children);
}
