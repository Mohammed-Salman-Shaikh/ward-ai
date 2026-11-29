package dev.ward.analysis.domain.swift;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import dev.ward.analysis.domain.rule.check.RuleCheck;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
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
  private static final Set<String> WRAPPERS = Set.of("declaration", "protocol_member_declaration");
  private static final Set<String> CASES =
      Set.of("union_style_enum_case_clause", "raw_value_style_enum_case_clause");
  private static final Set<String> ALIASES =
      Set.of("typealias_declaration", "protocol_associated_type_declaration");
  private static final Set<String> TYPES =
      Set.of(
          "class_declaration",
          "struct_declaration",
          "enum_declaration",
          "protocol_declaration",
          "extension_declaration"
      );
  private static final Set<String> PROPERTIES =
      Set.of("variable_declaration", "constant_declaration", "protocol_property_declaration");
  private static final Set<String> METHODS =
      Set.of("function_declaration", "protocol_method_declaration");
  private static final Set<String> INITIALIZERS =
      Set.of("initializer_declaration", "protocol_initializer_declaration");
  private static final Set<String> SUBSCRIPTS =
      Set.of("subscript_declaration", "protocol_subscript_declaration");
  private static final Set<String> STATIC = Set.of("static", "class");
  private static final Set<String> LIFE_CYCLE =
      Set.of(
          "loadView",
          "loadViewIfNeeded",
          "viewIsAppearing",
          "viewDidLoad",
          "viewWillAppear",
          "viewWillLayoutSubviews",
          "viewDidLayoutSubviews",
          "viewDidAppear",
          "viewWillDisappear",
          "viewDidDisappear",
          "willMove"
      );
  private static final Set<String> TYPE_KEYWORDS =
      Set.of("class", "actor", "struct", "enum", "protocol", "extension");
  private static final Set<String> ALIAS_KEYWORDS = Set.of("typealias", "associatedtype");
  private static final Set<String> PROPERTY_KEYWORDS = Set.of("var", "let");
  private static final String ATTRIBUTES = "attributes";
  private static final String ATTRIBUTE = "attribute";
  private static final String ATTRIBUTE_NAME = "attribute_name";
  private static final String HEAD_SUFFIX = "_head";
  private static final String TEXT = "text";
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

  /** The kinds of member, in the order they should be declared. */
  private enum Content {
    CASE("case"),
    TYPE_ALIAS("type alias"),
    SUBTYPE("nested type"),
    TYPE_PROPERTY("type property"),
    INSTANCE_PROPERTY("instance property"),
    IB_INSPECTABLE("inspectable property"),
    IB_OUTLET("outlet"),
    INITIALIZER("initializer"),
    TYPE_METHOD("type method"),
    LIFE_CYCLE("view life-cycle method"),
    ACTION("action"),
    OTHER_METHOD("method"),
    SUBSCRIPT("subscript"),
    DEINITIALIZER("deinitializer");

    private final String label;

    Content(final String label) {
      this.label = label;
    }
  }

  /** A member of a type: its kind and the token where its finding is reported. */
  private record Member(Content content, SyntaxNode at) {}

  @Override
  public List<RuleMatch> matches(final SyntaxNode root) {
    final List<RuleMatch> matches = new ArrayList<>();
    visit(root, matches);
    return List.copyOf(matches);
  }

  private void visit(final SyntaxNode node, final List<RuleMatch> matches) {
    if (BODIES.contains(node.kind())) {
      final List<Member> members = new ArrayList<>();
      collect(node, members);
      misplaced(members, matches);
    }
    node.children().forEach(child -> visit(child, matches));
  }

  private static void collect(final SyntaxNode parent, final List<Member> members) {
    for (final SyntaxNode child : parent.children()) {
      if (MEMBERS.contains(child.kind())) {
        classify(child).ifPresent(members::add);
      } else if (MEMBER_LISTS.contains(child.kind())) {
        collect(child, members);
      }
    }
  }

  /** Mirrors the scan of SwiftLint: each kind, in order, claims the members that follow its last. */
  private void misplaced(final List<Member> members, final List<RuleMatch> matches) {
    int last = -1;
    for (final Content content : Content.values()) {
      final List<Integer> others = new ArrayList<>();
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

  private RuleMatch report(final Member member) {
    return SwiftTrees.at(member.at(), message.replace(KIND_MARK, member.content().label));
  }

  private static Optional<Member> classify(final SyntaxNode member) {
    SyntaxNode declaration = member.children().isEmpty() ? member : member.children().get(0);
    while (WRAPPERS.contains(declaration.kind()) && !declaration.children().isEmpty()) {
      declaration = declaration.children().get(0);
    }
    final String kind = declaration.kind();
    if (CASES.contains(kind)) {
      return keyword(Content.CASE, declaration, Set.of("case"));
    }
    if (ALIASES.contains(kind)) {
      return keyword(Content.TYPE_ALIAS, declaration, ALIAS_KEYWORDS);
    }
    if (TYPES.contains(kind)) {
      return keyword(Content.SUBTYPE, declaration, TYPE_KEYWORDS);
    }
    return classifyMember(kind, declaration);
  }

  private static Optional<Member> classifyMember(final String kind, final SyntaxNode declaration) {
    if (PROPERTIES.contains(kind)) {
      return property(declaration);
    }
    if (METHODS.contains(kind)) {
      return method(declaration);
    }
    if (INITIALIZERS.contains(kind)) {
      return keyword(Content.INITIALIZER, declaration, Set.of("init"));
    }
    if (SUBSCRIPTS.contains(kind)) {
      return keyword(Content.SUBSCRIPT, declaration, Set.of("subscript"));
    }
    if ("deinitializer_declaration".equals(kind)) {
      return keyword(Content.DEINITIALIZER, declaration, Set.of("deinit"));
    }
    return Optional.empty();
  }

  private static Optional<Member> property(final SyntaxNode declaration) {
    final SyntaxNode head = head(declaration);
    final Optional<SyntaxNode> modifier = firstToken(head, STATIC, PROPERTY_KEYWORDS);
    if (modifier.isPresent()) {
      return Optional.of(new Member(Content.TYPE_PROPERTY, modifier.get()));
    }
    final Content content = propertyContent(head);
    return keyword(content, head, PROPERTY_KEYWORDS);
  }

  private static Content propertyContent(final SyntaxNode head) {
    if (hasAttribute(head, "IBOutlet")) {
      return Content.IB_OUTLET;
    }
    return hasAttribute(head, "IBInspectable")
        ? Content.IB_INSPECTABLE
        : Content.INSTANCE_PROPERTY;
  }

  private static Optional<Member> method(final SyntaxNode declaration) {
    final SyntaxNode head = head(declaration);
    final Optional<SyntaxNode> modifier = firstToken(head, STATIC, Set.of("func"));
    if (modifier.isPresent()) {
      return Optional.of(new Member(Content.TYPE_METHOD, modifier.get()));
    }
    return keyword(methodContent(declaration, head), head, Set.of("func"));
  }

  private static Content methodContent(final SyntaxNode declaration, final SyntaxNode head) {
    final boolean lifeCycle =
        SwiftTrees.child(declaration, "function_name")
            .map(name -> LIFE_CYCLE.contains(SwiftTrees.compact(name)))
            .orElse(false);
    if (lifeCycle) {
      return Content.LIFE_CYCLE;
    }
    final boolean action = hasAttribute(head, "IBAction") || hasAttribute(head, "IBSegueAction");
    return action ? Content.ACTION : Content.OTHER_METHOD;
  }

  /** Returns the head child of a declaration, or the declaration when its modifiers are direct. */
  private static SyntaxNode head(final SyntaxNode declaration) {
    return declaration.children().stream()
        .filter(child -> child.kind().endsWith(HEAD_SUFFIX))
        .findFirst()
        .orElse(declaration);
  }

  private static boolean hasAttribute(final SyntaxNode head, final String name) {
    return SwiftTrees.child(head, ATTRIBUTES)
        .map(
            attributes ->
                attributes.children().stream()
                    .filter(child -> ATTRIBUTE.equals(child.kind()))
                    .anyMatch(attribute -> named(attribute, name))
        )
        .orElse(false);
  }

  private static boolean named(final SyntaxNode attribute, final String name) {
    return SwiftTrees.child(attribute, ATTRIBUTE_NAME)
        .map(found -> name.equals(SwiftTrees.compact(found)))
        .orElse(false);
  }

  private static Optional<Member> keyword(
      final Content content,
      final SyntaxNode node,
      final Set<String> keywords
  ) {
    return firstToken(node, keywords, Set.of()).map(token -> new Member(content, token));
  }

  /** Returns the first token of {@code node} in {@code wanted}, if no {@code stop} token is first. */
  private static Optional<SyntaxNode> firstToken(
      final SyntaxNode node,
      final Set<String> wanted,
      final Set<String> stop
  ) {
    if (node.children().isEmpty()) {
      final Object text = node.fields().get(TEXT);
      return wanted.contains(text) ? Optional.of(node) : Optional.empty();
    }
    for (final SyntaxNode child : node.children()) {
      if (ATTRIBUTES.equals(child.kind())) {
        continue;
      }
      if (stops(child, stop)) {
        return Optional.empty();
      }
      final Optional<SyntaxNode> found = firstToken(child, wanted, stop);
      if (found.isPresent()) {
        return found;
      }
    }
    return Optional.empty();
  }

  private static boolean stops(final SyntaxNode child, final Set<String> stop) {
    return child.children().isEmpty() && stop.contains(child.fields().get(TEXT));
  }
}
