package dev.ward.analysis.domain.rule.check;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads the exception types named by an {@code except} clause and tells, by name, whether a later
 * clause of the same {@code try} would catch them. Built-in exceptions use the Python hierarchy;
 * any other name is taken to derive from {@code Exception}.
 */
final class PythonExceptionTypes {
  private static final String EXCEPT = "except";
  private static final String BASE = "BaseException";
  private static final String EXCEPTION = "Exception";
  private static final String OS_ERROR = "OSError";
  private static final String CONNECTION = "ConnectionError";
  private static final String UNICODE = "UnicodeError";
  private static final String AS = " as ";
  private static final Map<String, String> ALIASES =
      Map.of("IOError", OS_ERROR, "EnvironmentError", OS_ERROR, "WindowsError", OS_ERROR);
  private static final Map<String, String> PARENTS = parents();

  private PythonExceptionTypes() {}

  /** Returns whether every type of {@code clause} is caught by a clause of {@code later}. */
  static boolean caughtByLater(final String clause, final List<String> later) {
    final List<String> thrown = names(clause);
    return !thrown.isEmpty()
        && thrown.stream().allMatch(type -> later.stream().anyMatch(l -> catches(l, type)));
  }

  private static boolean catches(final String laterClause, final String type) {
    final List<String> caught = names(laterClause);
    return caught.isEmpty() || ancestors(type).stream().anyMatch(caught::contains);
  }

  private static List<String> ancestors(final String type) {
    final List<String> chain = new ArrayList<>();
    chain.add(type);
    String current = type;
    while (!BASE.equals(current)) {
      current = PARENTS.getOrDefault(current, EXCEPTION);
      chain.add(current);
    }
    return chain;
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
        .map(name -> ALIASES.getOrDefault(name, name))
        .toList();
  }

  private static Map<String, String> parents() {
    final Map<String, String> parents = new HashMap<>();
    parents.put(EXCEPTION, BASE);
    // shortcut: the idiom guards these before a broad `except Exception`, so that clause counts.
    link(parents, EXCEPTION, "KeyboardInterrupt", "SystemExit", "GeneratorExit");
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
    return Map.copyOf(parents);
  }

  private static void link(
      final Map<String,
      String> parents,
      final String parent,
      final String... children
  ) {
    for (final String child : children) {
      parents.put(child, parent);
    }
  }
}
