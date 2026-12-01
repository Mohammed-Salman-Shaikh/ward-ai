package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the exception types named by an {@code except} clause and tells, by name, whether a later
 * clause of the same {@code try} would catch them. Names are compared by their last dotted segment.
 * The bases of a type come from, in order: a class declared in the same file, the built-in
 * hierarchy, or the table of common standard-library exceptions (decimal, json, subprocess, socket,
 * ssl, urllib, asyncio), written from the Python documentation. A type found in none of them is
 * unknown and is taken to derive from {@code Exception} only, so a later handler hides a finding
 * only when it is {@code Exception}, {@code BaseException}, a bare {@code except}, or a type the
 * table or the file proves to be a supertype.
 */
final class PythonExceptionTypes {
  private static final String EXCEPT = "except";
  private static final String BASE = "BaseException";
  private static final String EXCEPTION = "Exception";
  private static final String OS_ERROR = "OSError";
  private static final String CONNECTION = "ConnectionError";
  private static final String UNICODE = "UnicodeError";
  private static final String AS = " as ";
  private static final Pattern CLASS = Pattern.compile(
      "^class\\s+(\\w+)\\s*(?:\\(([^)]*)\\))?\\s*:"
  );
  private static final Set<String> KINDS = Set.of("classdef");
  private static final Map<String, String> ALIASES =
      Map.of("IOError", OS_ERROR, "EnvironmentError", OS_ERROR, "WindowsError", OS_ERROR);
  private static final Map<String, List<String>> PARENTS = parents();

  private PythonExceptionTypes() {}

  /** Returns whether every type of {@code clause} is caught by a clause of {@code later}. */
  static boolean caughtByLater(
      final String clause,
      final List<String> later,
      final Map<String,
      List<String>> local
  ) {
    final List<String> thrown = names(clause);
    return !thrown.isEmpty()
        && thrown.stream()
            .allMatch(type -> later.stream().anyMatch(l -> catches(l, type, local)));
  }

  /** Returns the bases, by last name, of every class the tree declares. */
  static Map<String, List<String>> localClasses(final SyntaxNode root) {
    final Map<String, List<String>> classes = new HashMap<>();
    for (final SyntaxWalk.Visit visit : SyntaxWalk.visits(root, KINDS)) {
      final Matcher header = CLASS.matcher(SyntaxWalk.spacedText(visit.node()).strip());
      if (header.find()) {
        classes.put(header.group(1), bases(header.group(2)));
      }
    }
    return Map.copyOf(classes);
  }

  private static List<String> bases(final String list) {
    return list == null
        ? List.of()
        : Arrays.stream(list.split(","))
            .map(String::strip)
            .filter(base -> !base.isEmpty() && !base.contains("="))
            .map(PythonExceptionTypes::simple)
            .toList();
  }

  private static boolean catches(
      final String laterClause,
      final String type,
      final Map<String,
      List<String>> local
  ) {
    final List<String> caught = names(laterClause);
    return caught.isEmpty() || ancestors(type, local).stream().anyMatch(caught::contains);
  }

  /** Returns the type and every base it derives from, following all bases of each. */
  private static Set<String> ancestors(final String type, final Map<String, List<String>> local) {
    final Set<String> chain = new LinkedHashSet<>();
    final Deque<String> pending = new ArrayDeque<>(List.of(type));
    while (!pending.isEmpty()) {
      final String current = pending.poll();
      if (chain.add(current) && !BASE.equals(current)) {
        pending.addAll(local.containsKey(current) ? local.get(current) : known(current));
      }
    }
    return chain;
  }

  private static List<String> known(final String type) {
    return PARENTS.getOrDefault(type, List.of(EXCEPTION));
  }

  private static String simple(final String name) {
    return name.substring(name.lastIndexOf('.') + 1);
  }

  /** Returns the type names of a clause's text; empty for a bare {@code except}. */
  private static List<String> names(final String clause) {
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
        .map(name -> ALIASES.getOrDefault(simple(name), simple(name)))
        .toList();
  }

  private static Map<String, List<String>> parents() {
    final Map<String, List<String>> parents = new HashMap<>();
    link(parents, BASE, EXCEPTION);
    link(parents, BASE, "KeyboardInterrupt", "SystemExit", "GeneratorExit");
    link(parents, "ArithmeticError", "ZeroDivisionError", "OverflowError", "FloatingPointError");
    link(parents, "LookupError", "KeyError", "IndexError");
    link(parents, "ValueError", UNICODE);
    link(parents, UNICODE, "UnicodeDecodeError", "UnicodeEncodeError");
    link(parents, "RuntimeError", "NotImplementedError", "RecursionError");
    link(parents, "ImportError", "ModuleNotFoundError");
    link(parents, "NameError", "UnboundLocalError");
    link(parents, "SyntaxError", "IndentationError");
    link(parents, "IndentationError", "TabError");
    link(
        parents,
        OS_ERROR,
        CONNECTION,
        "FileNotFoundError",
        "PermissionError",
        "FileExistsError",
        "IsADirectoryError",
        "NotADirectoryError",
        "TimeoutError",
        "BlockingIOError",
        "ChildProcessError",
        "InterruptedError",
        "ProcessLookupError"
    );
    link(
        parents,
        CONNECTION,
        "BrokenPipeError",
        "ConnectionAbortedError",
        "ConnectionRefusedError",
        "ConnectionResetError"
    );
    standardLibrary(parents);
    parents.replaceAll((child, bases) -> List.copyOf(bases));
    return Map.copyOf(parents);
  }

  /** The common standard-library exceptions, from the documentation of each module. */
  private static void standardLibrary(final Map<String, List<String>> parents) {
    final String decimal = "DecimalException";
    link(parents, "ArithmeticError", decimal);
    link(parents, decimal, "Clamped", "Rounded", "Subnormal", "Inexact", "InvalidOperation");
    link(parents, decimal, "DivisionByZero", "FloatOperation", "Underflow", "Overflow");
    link(parents, "ZeroDivisionError", "DivisionByZero");
    link(parents, "TypeError", "FloatOperation");
    link(parents, "Inexact", "Underflow", "Overflow");
    link(parents, "Rounded", "Underflow", "Overflow");
    link(parents, "Subnormal", "Underflow");
    link(parents, "ValueError", "JSONDecodeError");
    link(parents, "SubprocessError", "CalledProcessError", "TimeoutExpired");
    link(parents, OS_ERROR, "herror", "gaierror", "SSLError", "URLError", "SameFileError");
    link(parents, "URLError", "HTTPError", "ContentTooShortError");
    link(parents, BASE, "CancelledError");
  }

  private static void link(
      final Map<String,
      List<String>> parents,
      final String parent,
      final String... children
  ) {
    for (final String child : children) {
      parents.computeIfAbsent(child, key -> new ArrayList<>()).add(parent);
    }
  }
}
