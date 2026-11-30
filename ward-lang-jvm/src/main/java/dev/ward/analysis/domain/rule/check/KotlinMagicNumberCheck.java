package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Reports each numeric literal other than -1, 0, 1 and 2, as Checkstyle's MagicNumber does with its
 * default ignored numbers. Literals in a {@code const val}, and in {@code hashCode} are
 * not reported, nor are a literal receiver ({@code 16.dp}) and a named argument value.
 *
 * <p>Shortcut: a sign is only read from a unary minus that applies to the literal alone, so {@code
 * -(5)} is reported as {@code 5}.
 */
public final class KotlinMagicNumberCheck implements UnitCheck {
  private static final Set<String> LITERALS =
      Set.of("IntegerLiteral", "LongLiteral", "HexLiteral", "BinLiteral", "RealLiteral");
  private static final String CONST = "const";
  private static final String ARGUMENT = "valueArgument";
  private static final String POSTFIX = "postfixUnaryExpression";
  private static final String PROPERTY = "propertyDeclaration";
  private static final String FUNCTION = "functionDeclaration";
  private static final String MODIFIERS = "modifierList";
  private static final String HASH_CODE = "hashCode";
  private static final String PREFIX = "prefixUnaryExpression";
  private static final String MINUS = "-";
  private static final String VALUE = "{value}";

  private final String message;

  /**
   * Creates the check.
   *
   * @param message the message of each finding; {@code {value}} stands for the literal
   */
  public KotlinMagicNumberCheck(final String message) {
    this.message = Objects.requireNonNull(message, "message");
  }

  @Override
  public List<RuleMatch> check(final SyntaxNode root, final SourceFile file) {
    final List<RuleMatch> matches = new ArrayList<>();
    visit(root, false, matches);
    return List.copyOf(matches);
  }

  private void visit(final SyntaxNode node, final boolean exempt, final List<RuleMatch> matches) {
    final boolean inside = exempt || isExempt(node);
    if (PREFIX.equals(node.kind()) && isSignedLiteral(node)) {
      final SyntaxNode literal = SyntaxWalk.leaves(node).get(1);
      report(literal, MINUS + KotlinDocs.text(literal), inside, matches);
    } else if (node.children().isEmpty()) {
      if (LITERALS.contains(node.kind())) {
        report(node, KotlinDocs.text(node), inside, matches);
      }
    } else {
      final boolean receiver = hasLiteralReceiver(node);
      for (int i = 0; i < node.children().size(); i++) {
        visit(node.children().get(i), inside || receiver && i == 0, matches);
      }
    }
  }

  private void report(
      final SyntaxNode literal,
      final String text,
      final boolean exempt,
      final List<RuleMatch> matches
  ) {
    if (!exempt && KotlinMagicValues.isMagic(text)) {
      matches.add(CheckSupport.at(literal.span(), message.replace(VALUE, text)));
    }
  }

  private static boolean isExempt(final SyntaxNode node) {
    if (ARGUMENT.equals(node.kind())) {
      return isNamedArgument(node);
    }
    if (PROPERTY.equals(node.kind())) {
      return KotlinDocs.childrenOf(node, MODIFIERS).stream()
          .flatMap(modifiers -> SyntaxWalk.leaves(modifiers).stream())
          .anyMatch(leaf -> CONST.equals(KotlinDocs.text(leaf)));
    }
    return FUNCTION.equals(node.kind()) && isHashCode(node);
  }

  private static boolean isNamedArgument(final SyntaxNode argument) {
    final List<SyntaxNode> leaves = SyntaxWalk.leaves(argument);
    return leaves.size() > 1 && "=".equals(KotlinDocs.text(leaves.get(1)));
  }

  /** Whether the node is a literal followed by a member access, as in {@code 16.dp}. */
  private static boolean hasLiteralReceiver(final SyntaxNode node) {
    if (!POSTFIX.equals(node.kind()) || node.children().size() < 2) {
      return false;
    }
    final List<SyntaxNode> leaves = SyntaxWalk.leaves(node);
    return leaves.size() > 2
        && LITERALS.contains(leaves.get(0).kind())
        && ".".equals(KotlinDocs.text(leaves.get(1)))
        && SyntaxWalk.leaves(node.children().get(0)).size() == 1;
  }

  private static boolean isHashCode(final SyntaxNode function) {
    return SyntaxWalk.leaves(function).stream()
        .anyMatch(leaf -> HASH_CODE.equals(KotlinDocs.text(leaf)));
  }

  private static boolean isSignedLiteral(final SyntaxNode prefix) {
    final List<SyntaxNode> leaves = SyntaxWalk.leaves(prefix);
    return leaves.size() == 2
        && MINUS.equals(KotlinDocs.text(leaves.get(0)))
        && LITERALS.contains(leaves.get(1).kind());
  }
}
