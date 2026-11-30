package dev.ward.analysis.domain.swift;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import dev.ward.analysis.domain.rule.check.RuleCheck;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Reports the members of a type that are declared out of the usual order, like SwiftLint's {@code
 * type_contents_order} with its default order: cases, type aliases, nested types, type properties,
 * instance properties, inspectable and outlet properties, initializers, type methods, view
 * life-cycle methods, actions, other methods, subscripts and the deinitializer. A member is
 * reported when a member of an earlier kind follows it. The {@code {kind}} in the message is the
 * kind of the misplaced member.
 *
 * <p>Shortcut: members inside a conditional compilation block ({@code #if}) are not read, while
 * SwiftLint flattens and checks them; read them when a corpus shows real misses there.
 */
public final class SwiftTypeContentsOrderCheck implements RuleCheck {
  private static final Set<String> BODIES =
      Set.of(
          "class_body",
          "struct_body",
          "extension_body",
          "protocol_body",
          "union_style_enum",
          "raw_value_style_enum"
      );
  private static final Set<String> MEMBERS =
      Set.of(
          "class_member",
          "struct_member",
          "extension_member",
          "protocol_member",
          "union_style_enum_member",
          "raw_value_style_enum_member"
      );
  private static final Set<String> MEMBER_LISTS =
      Set.of("union_style_enum_members", "raw_value_style_enum_members");
  private static final String KIND_MARK = "{kind}";

  private final String message;

  /**
   * Creates the check.
   *
   * @param message the message of each finding, with {@code {kind}} for the kind of the member
   */
  public SwiftTypeContentsOrderCheck(final String message) {
    this.message = message;
  }

  @Override
  public List<RuleMatch> matches(final SyntaxNode root) {
    final List<RuleMatch> matches = new ArrayList<>();
    visit(root, matches);
    return List.copyOf(matches);
  }

  private void visit(final SyntaxNode node, final List<RuleMatch> matches) {
    if (BODIES.contains(node.kind())) {
      final List<SwiftTypeMember> members = new ArrayList<>();
      collect(node, members);
      misplaced(members, matches);
    }
    node.children().forEach(child -> visit(child, matches));
  }

  private static void collect(final SyntaxNode parent, final List<SwiftTypeMember> members) {
    for (final SyntaxNode child : parent.children()) {
      if (MEMBERS.contains(child.kind())) {
        SwiftTypeMember.classify(child).ifPresent(members::add);
      } else if (MEMBER_LISTS.contains(child.kind())) {
        collect(child, members);
      }
    }
  }

  /** Mirrors the scan of SwiftLint: each kind, in order, claims the members that follow its last. */
  private void misplaced(final List<SwiftTypeMember> members, final List<RuleMatch> matches) {
    int last = -1;
    final List<Integer> others = new ArrayList<>();
    for (final SwiftTypeContent content : SwiftTypeContent.values()) {
      others.clear();
      for (int index = last + 1; index < members.size(); index++) {
        if (members.get(index).content() == content) {
          last = index;
        } else {
          others.add(index);
        }
      }
      for (final int index : others) {
        if (index < last) {
          matches.add(report(members.get(index)));
        }
      }
    }
  }

  private RuleMatch report(final SwiftTypeMember member) {
    return SwiftTrees.at(member.at(), message.replace(KIND_MARK, member.content().label()));
  }
}
