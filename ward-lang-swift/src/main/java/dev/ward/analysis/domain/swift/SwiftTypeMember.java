package dev.ward.analysis.domain.swift;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.Optional;
import java.util.Set;

/**
 * A member of a Swift type: its kind and the token where its finding is reported.
 *
 * @param content the kind of the member
 * @param at the token of the finding
 */
record SwiftTypeMember(SwiftTypeContent content, SyntaxNode at) {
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
  private static final String DEINITIALIZER = "deinitializer_declaration";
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
  private static final Set<String> FUNC = Set.of("func");

  /** The kind of a member node of a type body, or empty when it is no member SwiftLint orders. */
  static Optional<SwiftTypeMember> classify(final SyntaxNode member) {
    SyntaxNode declaration = member.children().isEmpty() ? member : member.children().get(0);
    while (WRAPPERS.contains(declaration.kind()) && !declaration.children().isEmpty()) {
      declaration = declaration.children().get(0);
    }
    final String kind = declaration.kind();
    if (CASES.contains(kind)) {
      return keyword(SwiftTypeContent.CASE, declaration, Set.of("case"));
    }
    if (ALIASES.contains(kind)) {
      return keyword(SwiftTypeContent.TYPE_ALIAS, declaration, ALIAS_KEYWORDS);
    }
    if (TYPES.contains(kind)) {
      return keyword(SwiftTypeContent.SUBTYPE, declaration, TYPE_KEYWORDS);
    }
    return classifyMember(kind, declaration);
  }

  private static Optional<SwiftTypeMember> classifyMember(
      final String kind,
      final SyntaxNode declaration
  ) {
    if (PROPERTIES.contains(kind)) {
      return property(declaration);
    }
    if (METHODS.contains(kind)) {
      return method(declaration);
    }
    if (INITIALIZERS.contains(kind)) {
      return keyword(SwiftTypeContent.INITIALIZER, declaration, Set.of("init"));
    }
    if (SUBSCRIPTS.contains(kind)) {
      return keyword(SwiftTypeContent.SUBSCRIPT, declaration, Set.of("subscript"));
    }
    if (DEINITIALIZER.equals(kind)) {
      return keyword(SwiftTypeContent.DEINITIALIZER, declaration, Set.of("deinit"));
    }
    return Optional.empty();
  }

  private static Optional<SwiftTypeMember> property(final SyntaxNode declaration) {
    final SyntaxNode head = SwiftDeclarationHeads.head(declaration);
    final Optional<SyntaxNode> modifier =
        SwiftDeclarationHeads.firstToken(head, STATIC, PROPERTY_KEYWORDS);
    if (modifier.isPresent()) {
      return Optional.of(new SwiftTypeMember(SwiftTypeContent.TYPE_PROPERTY, modifier.get()));
    }
    return keyword(propertyContent(head), head, PROPERTY_KEYWORDS);
  }

  private static SwiftTypeContent propertyContent(final SyntaxNode head) {
    if (SwiftDeclarationHeads.hasAttribute(head, "IBOutlet")) {
      return SwiftTypeContent.IB_OUTLET;
    }
    return SwiftDeclarationHeads.hasAttribute(head, "IBInspectable")
        ? SwiftTypeContent.IB_INSPECTABLE
        : SwiftTypeContent.INSTANCE_PROPERTY;
  }

  private static Optional<SwiftTypeMember> method(final SyntaxNode declaration) {
    final SyntaxNode head = SwiftDeclarationHeads.head(declaration);
    final Optional<SyntaxNode> modifier = SwiftDeclarationHeads.firstToken(head, STATIC, FUNC);
    if (modifier.isPresent()) {
      return Optional.of(new SwiftTypeMember(SwiftTypeContent.TYPE_METHOD, modifier.get()));
    }
    return keyword(methodContent(declaration, head), head, FUNC);
  }

  private static SwiftTypeContent methodContent(
      final SyntaxNode declaration,
      final SyntaxNode head
  ) {
    final boolean lifeCycle =
        SwiftTrees.child(declaration, "function_name")
            .map(name -> LIFE_CYCLE.contains(SwiftTrees.compact(name)))
            .orElse(false);
    if (lifeCycle) {
      return SwiftTypeContent.LIFE_CYCLE;
    }
    final boolean action =
        SwiftDeclarationHeads.hasAttribute(head, "IBAction")
            || SwiftDeclarationHeads.hasAttribute(head, "IBSegueAction");
    return action ? SwiftTypeContent.ACTION : SwiftTypeContent.OTHER_METHOD;
  }

  private static Optional<SwiftTypeMember> keyword(
      final SwiftTypeContent content,
      final SyntaxNode node,
      final Set<String> keywords
  ) {
    return SwiftDeclarationHeads.firstToken(node, keywords, Set.of())
        .map(token -> new SwiftTypeMember(content, token));
  }
}
