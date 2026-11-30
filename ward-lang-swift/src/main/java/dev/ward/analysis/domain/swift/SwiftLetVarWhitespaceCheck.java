package dev.ward.analysis.domain.swift;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import dev.ward.analysis.domain.rule.check.RuleCheck;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Reports a statement or member that follows a {@code let}/{@code var} declaration (or that a
 * declaration follows) without a blank line between them, like SwiftLint's {@code
 * let_var_whitespace}. Two declarations of properties or variables may touch, and so may two
 * statements that are not declarations. Lists inside a function body, closure or accessor are not
 * read, and neither are macro expansions such as {@code #warning}. A comment line counts as a
 * separating line, as in SwiftLint; the lines inside a block comment do not.
 *
 * <p>Shortcut: the cases of an enum inside a conditional compilation block are not read; read them
 * when a corpus shows real misses there. Carriage-return line ends count as newlines, while
 * SwiftLint does not count them.
 */
public final class SwiftLetVarWhitespaceCheck implements RuleCheck {
  private static final Set<String> BODIES =
      Set.of(
          "class_body",
          "struct_body",
          "extension_body",
          "protocol_body",
          "union_style_enum",
          "raw_value_style_enum"
      );
  private static final Set<String> BLOCKS = Set.of("code_block", "closure_expression");
  private static final Set<String> WRAPPERS =
      Set.of("statement", "declaration", "protocol_member_declaration");
  private static final Set<String> VARIABLES =
      Set.of("variable_declaration", "constant_declaration", "protocol_property_declaration");
  private static final Set<String> MEMBER_LISTS =
      Set.of("union_style_enum_members", "raw_value_style_enum_members");
  private static final String MEMBER_SUFFIX = "_member";
  private static final String STATEMENTS = "statements";
  private static final String STATEMENTS_IMPL = "statements_impl";
  private static final String STATEMENT = "statement";
  private static final String TOP_LEVEL = "top_level";
  private static final String COMMENT = "comment";
  private static final String MACRO_MARK = "#";
  private static final String TEXT = "text";
  private static final int SEPARATING_NEWLINES = 2;

  private final String message;

  /**
   * Creates the check.
   *
   * @param message the message of each finding
   */
  public SwiftLetVarWhitespaceCheck(final String message) {
    this.message = message;
  }

  @Override
  public List<RuleMatch> matches(final SyntaxNode root) {
    final List<SyntaxNode> blockComments =
        SwiftTrees.descendants(root, COMMENT)
            .stream()
            .filter(comment -> comment.span().endLine() > comment.span().startLine())
            .toList();
    final List<RuleMatch> matches = new ArrayList<>();
    walk(root, true, blockComments, matches);
    return List.copyOf(matches);
  }

  private void walk(
      final SyntaxNode node,
      final boolean valid,
      final List<SyntaxNode> blockComments,
      final List<RuleMatch> matches
  ) {
    final boolean inside = isValidContext(node.kind(), valid);
    if (BODIES.contains(node.kind())) {
      final List<SyntaxNode> members = new ArrayList<>();
      collectMembers(node, members);
      check(members, blockComments, matches);
    } else if (STATEMENTS.equals(node.kind()) && inside) {
      check(statementsOf(node), blockComments, matches);
    }
    node.children().forEach(child -> walk(child, inside, blockComments, matches));
  }

  /** Whether the lists below a node of {@code kind} are read, given the context above it. */
  private static boolean isValidContext(final String kind, final boolean above) {
    if (BLOCKS.contains(kind)) {
      return false;
    }
    return above || BODIES.contains(kind) || TOP_LEVEL.equals(kind);
  }

  private static void collectMembers(final SyntaxNode node, final List<SyntaxNode> out) {
    for (final SyntaxNode child : node.children()) {
      if (child.kind().endsWith(MEMBER_SUFFIX)) {
        out.add(child);
      } else if (MEMBER_LISTS.contains(child.kind())) {
        collectMembers(child, out);
      }
    }
  }

  /** The statements of a {@code statements} node, which nests each next one in the last child. */
  private static List<SyntaxNode> statementsOf(final SyntaxNode node) {
    final List<SyntaxNode> out = new ArrayList<>();
    SyntaxNode current = node.children().isEmpty() ? null : node.children().get(0);
    while (current != null) {
      SyntaxNode next = null;
      for (final SyntaxNode child : current.children()) {
        if (STATEMENT.equals(child.kind())) {
          out.add(child);
        } else if (STATEMENTS_IMPL.equals(child.kind())) {
          next = child;
        }
      }
      current = next;
    }
    return out;
  }

  private void check(
      final List<SyntaxNode> items,
      final List<SyntaxNode> blockComments,
      final List<RuleMatch> matches
  ) {
    for (int i = 0; i + 1 < items.size(); i++) {
      final SyntaxNode item = unwrap(items.get(i));
      final SyntaxNode next = unwrap(items.get(i + 1));
      if (isVariable(item) != isVariable(next)
          && !isMacro(item)
          && !isMacro(next)
          && newlinesBetween(item, next, blockComments) < SEPARATING_NEWLINES) {
        matches.add(SwiftTrees.at(next, message));
      }
    }
  }

  /** The declaration, statement or expression that a statement or member wraps. */
  private static SyntaxNode unwrap(final SyntaxNode item) {
    SyntaxNode current = item;
    while (!current.children().isEmpty()
        && (WRAPPERS.contains(current.kind()) || current.kind().endsWith(MEMBER_SUFFIX))) {
      current = current.children().get(0);
    }
    return current;
  }

  private static boolean isVariable(final SyntaxNode item) {
    return VARIABLES.contains(item.kind());
  }

  private static boolean isMacro(final SyntaxNode item) {
    SyntaxNode current = item;
    while (!current.children().isEmpty()) {
      current = current.children().get(0);
    }
    return MACRO_MARK.equals(current.fields().get(TEXT));
  }

  /** The line breaks between two items outside block comments; a comment line has its own. */
  private static int newlinesBetween(
      final SyntaxNode item,
      final SyntaxNode next,
      final List<SyntaxNode> blockComments
  ) {
    int newlines = next.span().startLine() - item.span().endLine();
    if (newlines < SEPARATING_NEWLINES) {
      return newlines;
    }
    for (final SyntaxNode comment : blockComments) {
      if (comment.span().startOffset() >= item.span().endOffset()
          && comment.span().endOffset() <= next.span().startOffset()) {
        newlines -= comment.span().endLine() - comment.span().startLine();
      }
    }
    return newlines;
  }
}
