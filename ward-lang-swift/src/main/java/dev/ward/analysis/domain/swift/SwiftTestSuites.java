package dev.ward.analysis.domain.swift;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Recognizes the Swift test code of one file: XCTest classes, Swift Testing suites and tests. */
final class SwiftTestSuites {
  private static final String CLASS = "class_declaration";
  private static final String ATTRIBUTES = "attributes";
  private static final String ATTRIBUTE = "attribute";
  private static final String ATTRIBUTE_NAME = "attribute_name";
  private static final String FUNCTION = "function_declaration";
  private static final Set<String> TYPES =
      Set.of(CLASS, "struct_declaration", "enum_declaration", "extension_declaration");

  private final Set<String> testClasses;

  /**
   * Finds the classes of {@code root} that inherit from one of {@code parents}.
   *
   * @param root the syntax tree of the file
   * @param parents the names of the base classes of test cases
   */
  SwiftTestSuites(final SyntaxNode root, final Set<String> parents) {
    this.testClasses = new HashSet<>();
    SwiftTrees.descendants(root, CLASS).stream()
        .filter(node -> inherits(node, parents))
        .forEach(node -> testClasses.add(className(node)));
  }

  private static boolean inherits(final SyntaxNode node, final Set<String> parents) {
    return SwiftNodes.inheritedTypes(node).stream()
        .map(SwiftNodes::pathOf)
        .anyMatch(path -> path.size() == 1 && parents.contains(path.get(0)));
  }

  private static String className(final SyntaxNode node) {
    return SwiftTrees.child(node, "class_name").map(SwiftTrees::compact).orElse("");
  }

  /** Returns whether {@code node} is a class that inherits from a test base class. */
  boolean isTestClass(final SyntaxNode node) {
    return CLASS.equals(node.kind()) && testClasses.contains(className(node));
  }

  /** Returns whether {@code node} extends a test class of this file. */
  boolean extendsTestClass(final SyntaxNode node) {
    final SyntaxNode type = SwiftNodes.typeChild(node);
    return type != null && testClasses.contains(SwiftTrees.compact(type));
  }

  /** Returns whether a type is marked {@code @Suite} or has a member function marked {@code @Test}. */
  static boolean isSuite(final SyntaxNode node) {
    return hasAttribute(node, "Suite") || members(node).stream().anyMatch(SwiftTestSuites::isTest);
  }

  /** Returns whether a function is marked {@code @Test}. */
  static boolean isTest(final SyntaxNode function) {
    return hasAttribute(function, "Test");
  }

  private static boolean hasAttribute(final SyntaxNode declaration, final String name) {
    final SyntaxNode owner =
        SwiftTrees.child(declaration, "function_head").orElse(declaration);
    return SwiftTrees.child(owner, ATTRIBUTES)
        .map(attributes -> SwiftTrees.descendants(attributes, ATTRIBUTE))
        .orElse(List.of())
        .stream()
        .anyMatch(
            attribute ->
                SwiftTrees.child(attribute, ATTRIBUTE_NAME)
                    .map(SwiftTrees::compact)
                    .filter(name::equals)
                    .isPresent()
        );
  }

  /** The functions declared directly in a type, not in a nested type or function. */
  private static List<SyntaxNode> members(final SyntaxNode type) {
    final List<SyntaxNode> out = new ArrayList<>();
    type.children().forEach(child -> collect(child, out));
    return out;
  }

  private static void collect(final SyntaxNode node, final List<SyntaxNode> out) {
    if (FUNCTION.equals(node.kind())) {
      out.add(node);
    } else if (!TYPES.contains(node.kind())) {
      node.children().forEach(child -> collect(child, out));
    }
  }
}
