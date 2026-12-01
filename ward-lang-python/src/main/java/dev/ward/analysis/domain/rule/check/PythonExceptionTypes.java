package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the exception types named by an {@code except} clause and tells whether a later clause of
 * the same {@code try} would catch them. A type is a last dotted segment, except for a class of
 * another module of the project that the file imports, which is the dotted name of the module that
 * declares it (see {@link ExceptionScope}). The bases of a type come from, in order: a class
 * declared in the same file, a class of the project, the built-in hierarchy, or the table of common
 * standard-library exceptions (see {@link PythonExceptionTable}). A type found in none of them is
 * unknown and is taken to derive from {@code Exception} only, so a later handler hides a finding
 * only when it is {@code Exception}, {@code BaseException}, a bare {@code except}, or a type the
 * table, the file or the project proves to be a supertype.
 */
final class PythonExceptionTypes {
  private static final String EXCEPT = "except";
  private static final String AS = " as ";
  private static final Pattern CLASS = Pattern.compile(
      "^class\\s+(\\w+)\\s*(?:\\(([^)]*)\\))?\\s*:"
  );
  private static final Set<String> KINDS = Set.of("classdef");

  private PythonExceptionTypes() {}

  /** Returns whether every type of {@code clause} is caught by a clause of {@code later}. */
  static boolean caughtByLater(
      final String clause,
      final List<String> later,
      final Map<String,
      List<String>> local
  ) {
    return caughtByLater(clause, later, ExceptionScope.local(local));
  }

  /**
   * Returns whether every type of {@code clause} is caught by a clause of {@code later}, with the
   * types read through the imports and project classes of {@code scope}.
   */
  static boolean caughtByLater(
      final String clause,
      final List<String> later,
      final ExceptionScope scope
  ) {
    final List<String> thrown = names(clause, scope);
    return !thrown.isEmpty()
        && thrown.stream()
            .allMatch(type -> later.stream().anyMatch(l -> catches(l, type, scope)));
  }

  /** Returns the bases, by last name, of every class the tree declares. */
  static Map<String, List<String>> localClasses(final SyntaxNode root) {
    return localClasses(root, PythonExceptionTypes::simple);
  }

  /** Returns the bases of every class the tree declares, each named by {@code id}. */
  static Map<String, List<String>> localClasses(
      final SyntaxNode root,
      final UnaryOperator<String> id
  ) {
    final Map<String, List<String>> classes = new HashMap<>();
    for (final SyntaxWalk.Visit visit : SyntaxWalk.visits(root, KINDS)) {
      final Matcher header = CLASS.matcher(SyntaxWalk.spacedText(visit.node()).strip());
      if (header.find()) {
        classes.put(header.group(1), bases(header.group(2), id));
      }
    }
    return Map.copyOf(classes);
  }

  private static List<String> bases(final String list, final UnaryOperator<String> id) {
    return list == null
        ? List.of()
        : Arrays.stream(list.split(","))
            .map(String::strip)
            .filter(base -> !base.isEmpty() && !base.contains("="))
            .map(id)
            .toList();
  }

  private static boolean catches(
      final String laterClause,
      final String type,
      final ExceptionScope scope
  ) {
    final List<String> caught = names(laterClause, scope);
    return caught.isEmpty() || ancestors(type, scope).stream().anyMatch(caught::contains);
  }

  /** Returns the type and every base it derives from, following all bases of each. */
  private static Set<String> ancestors(final String type, final ExceptionScope scope) {
    final Set<String> chain = new LinkedHashSet<>();
    final Deque<String> pending = new ArrayDeque<>(List.of(type));
    while (!pending.isEmpty()) {
      final String current = scope.canonical(pending.poll());
      if (chain.add(current) && !PythonExceptionTable.BASE.equals(current)) {
        pending.addAll(scope.basesOf(current));
      }
    }
    return chain;
  }

  /** The last dotted segment of a name. */
  static String simple(final String name) {
    return name.substring(name.lastIndexOf('.') + 1);
  }

  /** Returns the type names of a clause's text; empty for a bare {@code except}. */
  private static List<String> names(final String clause, final ExceptionScope scope) {
    String text = clause.strip();
    if (text.startsWith(EXCEPT)) {
      text = text.substring(EXCEPT.length());
    }
    final int alias = text.indexOf(AS);
    if (alias >= 0) {
      text = text.substring(0, alias);
    }
    return Arrays.stream(text.replaceAll("[()*\\s]", "").split(","))
        .filter(name -> !name.isEmpty())
        .map(scope::id)
        .toList();
  }
}
