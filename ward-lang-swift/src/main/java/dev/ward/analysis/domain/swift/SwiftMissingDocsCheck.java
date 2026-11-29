package dev.ward.analysis.domain.swift;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import dev.ward.analysis.domain.rule.check.RuleCheck;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Reports each {@code public} or {@code open} declaration without a doc comment, like SwiftLint's
 * {@code missing_docs} with its defaults. The access level follows the enclosing scope: a member of
 * a type is internal unless it says otherwise, a member of a protocol has the protocol's level, and
 * a member of an extension has the extension's level unless it says otherwise. A type or extension
 * that names a supertype is skipped with everything inside it, an extension is never reported
 * itself, and a declaration marked {@code override} or inside a body is never reported.
 */
public final class SwiftMissingDocsCheck implements RuleCheck {
  private static final String COMMENT = "comment";
  private static final String PAREN = "(";
  private static final String OVERRIDE = "override";
  private static final String TILDE = "~";
  private static final String INHERITANCE = "type_inheritance_clause";
  private static final Set<String> STOP = Set.of("code_block", "closure_expression");
  private static final Set<String> ENUM_CASES =
      Set.of("union_style_enum_case_clause", "raw_value_style_enum_case_clause");
  private static final Map<String, Level> LEVELS =
      Map.of(
          "private",
          Level.PRIVATE,
          "fileprivate",
          Level.FILEPRIVATE,
          "internal",
          Level.INTERNAL,
          "public",
          Level.PUBLIC,
          "open",
          Level.OPEN
      );

  /** The keywords that open each declaration kind; what precedes one is a modifier. */
  private static final Map<String, Set<String>> KEYWORDS =
      Map.ofEntries(
          Map.entry("class_declaration", Set.of("class", "actor")),
          Map.entry("struct_declaration", Set.of("struct")),
          Map.entry("enum_declaration", Set.of("enum")),
          Map.entry("protocol_declaration", Set.of("protocol")),
          Map.entry("extension_declaration", Set.of("extension")),
          Map.entry("function_declaration", Set.of("func")),
          Map.entry("protocol_method_declaration", Set.of("func")),
          Map.entry("initializer_declaration", Set.of("init")),
          Map.entry("protocol_initializer_declaration", Set.of("init")),
          Map.entry("subscript_declaration", Set.of("subscript")),
          Map.entry("protocol_subscript_declaration", Set.of("subscript")),
          Map.entry("variable_declaration", Set.of("var")),
          Map.entry("protocol_property_declaration", Set.of("var")),
          Map.entry("constant_declaration", Set.of("let")),
          Map.entry("typealias_declaration", Set.of("typealias")),
          Map.entry("protocol_associated_type_declaration", Set.of("associatedtype"))
      );

  private static final Map<String, ScopeKind> SCOPES =
      Map.of(
          "class_declaration",
          ScopeKind.TYPE,
          "struct_declaration",
          ScopeKind.TYPE,
          "enum_declaration",
          ScopeKind.ENUM,
          "protocol_declaration",
          ScopeKind.PROTOCOL,
          "extension_declaration",
          ScopeKind.EXTENSION
      );

  /** Access levels from the narrowest to the widest. */
  private enum Level {
    PRIVATE,
    FILEPRIVATE,
    INTERNAL,
    PUBLIC,
    OPEN;

    boolean isExposed() {
      return compareTo(PUBLIC) >= 0;
    }
  }

  private enum ScopeKind {
    TOP,
    TYPE,
    ENUM,
    PROTOCOL,
    EXTENSION
  }

  private record Scope(ScopeKind kind, Level level) {}

  private final String message;

  /**
   * Creates the check.
   *
   * @param message the message of each finding
   */
  public SwiftMissingDocsCheck(final String message) {
    this.message = message;
  }

  @Override
  public List<RuleMatch> matches(final SyntaxNode root) {
    final List<SyntaxNode> items = new ArrayList<>(SwiftTrees.leaves(root));
    items.addAll(SwiftTrees.descendants(root, COMMENT));
    items.sort(Comparator.comparingInt(item -> item.span().startOffset()));
    final List<RuleMatch> matches = new ArrayList<>();
    visitChildren(root, new Scope(ScopeKind.TOP, Level.INTERNAL), items, matches);
    return List.copyOf(matches);
  }

  private void visitChildren(
      final SyntaxNode node,
      final Scope scope,
      final List<SyntaxNode> items,
      final List<RuleMatch> matches
  ) {
    for (final SyntaxNode child : node.children()) {
      visit(child, scope, items, matches);
    }
  }

  private void visit(
      final SyntaxNode node,
      final Scope scope,
      final List<SyntaxNode> items,
      final List<RuleMatch> matches
  ) {
    final Set<String> keywords = KEYWORDS.get(node.kind());
    if (STOP.contains(node.kind())) {
      return;
    }
    if (ENUM_CASES.contains(node.kind())) {
      if (scope.kind() == ScopeKind.ENUM && scope.level().isExposed()) {
        report(node, items, matches);
      }
    } else if (keywords == null) {
      visitChildren(node, scope, items, matches);
    } else {
      visitDeclaration(node, keywords, scope, items, matches);
    }
  }

  private void visitDeclaration(
      final SyntaxNode node,
      final Set<String> keywords,
      final Scope scope,
      final List<SyntaxNode> items,
      final List<RuleMatch> matches
  ) {
    final List<String> modifiers = modifiers(node, keywords);
    final Level level = effective(scope, explicitLevel(modifiers));
    final ScopeKind kind = SCOPES.getOrDefault(node.kind(), ScopeKind.TOP);
    if (kind == ScopeKind.TOP) {
      reportMember(node, modifiers, level, items, matches);
    } else if (!inherits(node)) {
      if (kind != ScopeKind.EXTENSION) {
        reportMember(node, modifiers, level, items, matches);
      }
      visitChildren(node, new Scope(kind, level), items, matches);
    }
  }

  private void reportMember(
      final SyntaxNode node,
      final List<String> modifiers,
      final Level level,
      final List<SyntaxNode> items,
      final List<RuleMatch> matches
  ) {
    if (level.isExposed() && !modifiers.contains(OVERRIDE)) {
      report(node, items, matches);
    }
  }

  private void report(
      final SyntaxNode node,
      final List<SyntaxNode> items,
      final List<RuleMatch> matches
  ) {
    if (!documented(node, items)) {
      matches.add(SwiftTrees.at(node, message));
    }
  }

  private static Level effective(final Scope scope, final Optional<Level> explicit) {
    return switch (scope.kind()) {
      case TOP -> explicit.orElse(Level.INTERNAL);
      case TYPE, ENUM -> explicit.orElse(narrowedToInternal(scope.level()));
      case PROTOCOL -> scope.level();
      case EXTENSION -> explicit.orElse(scope.level());
      default -> Level.INTERNAL;
    };
  }

  private static Level narrowedToInternal(final Level level) {
    return level.compareTo(Level.INTERNAL) >= 0 ? Level.INTERNAL : level;
  }

  /** The tokens of the declaration before its keyword: attributes and modifiers. */
  private static List<String> modifiers(final SyntaxNode node, final Set<String> keywords) {
    final List<String> tokens = new ArrayList<>();
    collectUntilKeyword(node, keywords, tokens);
    return tokens;
  }

  /** Adds the tokens in order and returns true once it reaches a keyword. */
  private static boolean collectUntilKeyword(
      final SyntaxNode node,
      final Set<String> keywords,
      final List<String> tokens
  ) {
    if (node.children().isEmpty()) {
      final String text = node.fields().get("text");
      if (text == null || COMMENT.equals(node.kind())) {
        return false;
      }
      if (keywords.contains(text)) {
        return true;
      }
      tokens.add(text);
      return false;
    }
    return node.children().stream().anyMatch(child -> collectUntilKeyword(child, keywords, tokens));
  }

  /** The access level the modifiers state; a level with {@code (set)} only limits the setter. */
  private static Optional<Level> explicitLevel(final List<String> modifiers) {
    for (int index = 0; index < modifiers.size(); index++) {
      final Level level = LEVELS.get(modifiers.get(index));
      final boolean setterOnly =
          index + 1 < modifiers.size() && PAREN.equals(modifiers.get(index + 1));
      if (level != null && !setterOnly) {
        return Optional.of(level);
      }
    }
    return Optional.empty();
  }

  /** Whether the type or extension names a supertype other than a suppressed one like ~Copyable. */
  private static boolean inherits(final SyntaxNode node) {
    return node.children().stream()
        .filter(child -> !isBodyOrGeneric(child))
        .anyMatch(
            child -> INHERITANCE.equals(child.kind())
                ? namesSupertype(child)
                : inherits(child)
        );
  }

  private static boolean isBodyOrGeneric(final SyntaxNode node) {
    final String kind = node.kind();
    return kind.endsWith("body") || kind.endsWith("members") || kind.startsWith("generic_");
  }

  private static boolean namesSupertype(final SyntaxNode clause) {
    return SwiftTrees.descendants(clause, "type_inheritance_item").stream()
        .anyMatch(item -> !TILDE.equals(SwiftTrees.leaves(item).getFirst().fields().get("text")));
  }

  /** Whether the item just before the declaration is a doc comment. */
  private static boolean documented(final SyntaxNode node, final List<SyntaxNode> items) {
    final int start = node.span().startOffset();
    int low = 0;
    int high = items.size();
    while (low < high) {
      final int middle = (low + high) >>> 1;
      if (items.get(middle).span().startOffset() < start) {
        low = middle + 1;
      } else {
        high = middle;
      }
    }
    return low > 0 && SwiftOrphanedDocCommentCheck.isDoc(items.get(low - 1));
  }
}
