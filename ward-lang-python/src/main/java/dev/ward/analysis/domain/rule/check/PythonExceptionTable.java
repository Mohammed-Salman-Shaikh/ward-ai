package dev.ward.analysis.domain.rule.check;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The bases of the built-in exceptions and of the common standard-library ones (decimal, json,
 * subprocess, socket, ssl, urllib, asyncio), written from the Python documentation. A type found in
 * none of them is taken to derive from {@code Exception} only.
 */
final class PythonExceptionTable {
  /** The root of every exception. */
  static final String BASE = "BaseException";

  private static final String EXCEPTION = "Exception";
  private static final String OS_ERROR = "OSError";
  private static final String CONNECTION = "ConnectionError";
  private static final String UNICODE = "UnicodeError";
  private static final Map<String, String> ALIASES =
      Map.of("IOError", OS_ERROR, "EnvironmentError", OS_ERROR, "WindowsError", OS_ERROR);
  private static final Map<String, List<String>> PARENTS = parents();

  private PythonExceptionTable() {}

  /** The bases of the type with this last name; {@code Exception} for a name the table lacks. */
  static List<String> parentsOf(final String type) {
    return PARENTS.getOrDefault(type, List.of(EXCEPTION));
  }

  /** The name an alias of a built-in exception stands for, such as {@code OSError} for IOError. */
  static String canonical(final String type) {
    return ALIASES.getOrDefault(type, type);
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
      addParent(parents, child, parent);
    }
  }

  private static void addParent(
      final Map<String,
      List<String>> parents,
      final String child,
      final String parent
  ) {
    parents.computeIfAbsent(child, key -> new ArrayList<>()).add(parent);
  }
}
