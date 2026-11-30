package dev.ward.analysis.domain.swift;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import dev.ward.analysis.domain.rule.check.RuleCheck;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Reports enum cases that are not in alphabetical order, like SwiftLint's {@code
 * sorted_enum_cases}: the elements inside one {@code case} declaration, and the {@code case}
 * declarations of an enum by their first element. Names compare without regard to case. An enum
 * marked {@code @frozen} is skipped.
 *
 * <p>shortcut: names compare with {@link String#CASE_INSENSITIVE_ORDER}, not the locale-aware
 * comparison of SwiftLint, so accented names can order differently; use a collator if a corpus
 * shows a difference.
 */
public final class SwiftSortedEnumCasesCheck implements RuleCheck {
  private static final String ENUM = "enum_declaration";
  private static final String CLAUSE_SUFFIX = "_case_clause";
  private static final String CASE_NAME = "enum_case_name";
  private static final String ENUM_KEYWORD = "enum";
  private static final String FROZEN = "frozen";
  private static final String TEXT = "text";

  private final String message;

  /**
   * Creates the check.
   *
   * @param message the message of each finding
   */
  public SwiftSortedEnumCasesCheck(final String message) {
    this.message = message;
  }

  @Override
  public List<RuleMatch> matches(final SyntaxNode root) {
    final List<RuleMatch> matches = new ArrayList<>();
    for (final SyntaxNode enumeration : SwiftTrees.descendants(root, ENUM)) {
      if (!frozen(enumeration)) {
        check(enumeration, matches);
      }
    }
    return List.copyOf(matches);
  }

  /** Whether an {@code @frozen} attribute precedes the {@code enum} keyword. */
  private static boolean frozen(final SyntaxNode enumeration) {
    for (final SyntaxNode leaf : SwiftTrees.leaves(enumeration)) {
      final String text = String.valueOf(leaf.fields().get(TEXT));
      if (ENUM_KEYWORD.equals(text)) {
        return false;
      }
      if (FROZEN.equals(text)) {
        return true;
      }
    }
    return false;
  }

  private void check(final SyntaxNode enumeration, final List<RuleMatch> out) {
    final List<SyntaxNode> clauses = new ArrayList<>();
    collectClauses(enumeration, clauses);
    final List<SyntaxNode> firsts = new ArrayList<>();
    final List<SyntaxNode> owners = new ArrayList<>();
    for (final SyntaxNode clause : clauses) {
      final List<SyntaxNode> names = SwiftTrees.descendants(clause, CASE_NAME);
      report(names, names, out);
      if (!names.isEmpty()) {
        firsts.add(names.get(0));
        owners.add(clause);
      }
    }
    report(firsts, owners, out);
  }

  /** Reports {@code targets.get(i)} where the i-th of {@code names} is out of place. */
  private void report(
      final List<SyntaxNode> names,
      final List<SyntaxNode> targets,
      final List<RuleMatch> out
  ) {
    final List<SyntaxNode> sorted = new ArrayList<>(names);
    sorted.sort(Comparator.comparing(SwiftTrees::compact, String.CASE_INSENSITIVE_ORDER));
    for (int i = 0; i < names.size(); i++) {
      if (!names.get(i).equals(sorted.get(i))) {
        out.add(SwiftTrees.at(targets.get(i), message));
      }
    }
  }

  /** Collects the case declarations of one enum, leaving out those of nested enums. */
  private static void collectClauses(final SyntaxNode node, final List<SyntaxNode> out) {
    for (final SyntaxNode child : node.children()) {
      if (child.kind().endsWith(CLAUSE_SUFFIX)) {
        out.add(child);
      } else if (!ENUM.equals(child.kind())) {
        collectClauses(child, out);
      }
    }
  }
}
