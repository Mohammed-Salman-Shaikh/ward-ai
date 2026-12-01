package dev.ward.analysis.domain.rule.check;

import static java.util.Map.entry;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reports a {@code catch} clause that only rethrows the caught exception, like detekt {@code
 * RethrowCaughtException}, unless a later clause of the same {@code try} catches its type: the
 * rethrow then lets the exception escape the broader clause. Types are compared by name, with the
 * common JVM and coroutine hierarchy; a type that is not in it is taken to derive from {@code
 * Exception}.
 */
public final class KotlinRethrowCatchCheck implements RuleCheck {
  private static final Set<String> KINDS = Set.of("tryExpression");
  private static final String CATCH = "catchBlock";
  private static final String HEADER = "^catch\\s*\\(\\s*(\\w+)\\s*:\\s*([^)]*?)\\s*\\)";
  private static final Pattern RETHROW =
      Pattern.compile(HEADER + "\\s*\\{\\s*throw\\s*\\1\\s*\\}$");
  private static final Pattern CAUGHT = Pattern.compile(HEADER);
  private static final String THROWABLE = "Throwable";
  private static final String EXCEPTION = "Exception";
  private static final String RUNTIME = "RuntimeException";
  private static final String ILLEGAL_STATE = "IllegalStateException";
  private static final String ILLEGAL_ARGUMENT = "IllegalArgumentException";
  private static final String CANCELLATION = "CancellationException";
  private static final String IO = "IOException";
  private static final String ERROR = "Error";
  private static final Map<String, String> PARENTS =
      Map.ofEntries(
          entry(EXCEPTION, THROWABLE),
          entry(ERROR, THROWABLE),
          entry("OutOfMemoryError", ERROR),
          entry("StackOverflowError", ERROR),
          entry("AssertionError", ERROR),
          entry(RUNTIME, EXCEPTION),
          entry(ILLEGAL_STATE, RUNTIME),
          entry(ILLEGAL_ARGUMENT, RUNTIME),
          entry(CANCELLATION, ILLEGAL_STATE),
          entry("TimeoutCancellationException", CANCELLATION),
          entry("NumberFormatException", ILLEGAL_ARGUMENT),
          entry("UnsupportedOperationException", RUNTIME),
          entry("IndexOutOfBoundsException", RUNTIME),
          entry("NullPointerException", RUNTIME),
          entry("ClassCastException", RUNTIME),
          entry("ArithmeticException", RUNTIME),
          entry("NoSuchElementException", RUNTIME),
          entry("ConcurrentModificationException", RUNTIME),
          entry(IO, EXCEPTION),
          entry("FileNotFoundException", IO),
          entry("EOFException", IO),
          entry("InterruptedException", EXCEPTION),
          entry("TimeoutException", EXCEPTION),
          entry("ExecutionException", EXCEPTION)
      );

  private final String message;

  /**
   * Creates the check.
   *
   * @param message the message of each finding
   */
  public KotlinRethrowCatchCheck(final String message) {
    this.message = Objects.requireNonNull(message, "message");
  }

  @Override
  public List<RuleMatch> matches(final SyntaxNode root) {
    final List<RuleMatch> found = new ArrayList<>();
    for (final SyntaxWalk.Visit visit : SyntaxWalk.visits(root, KINDS)) {
      final List<SyntaxNode> clauses =
          visit.node().children().stream().filter(c -> CATCH.equals(c.kind())).toList();
      for (int index = 0; index < clauses.size(); index++) {
        final String type = rethrownType(clauses.get(index));
        if (type != null && !caughtLater(type, clauses.subList(index + 1, clauses.size()))) {
          found.add(new RuleMatch(clauses.get(index).span(), message));
        }
      }
    }
    return List.copyOf(found);
  }

  private static String rethrownType(final SyntaxNode clause) {
    final Matcher matcher = RETHROW.matcher(SyntaxWalk.text(clause));
    return matcher.matches() ? simpleName(matcher.group(2)) : null;
  }

  private static boolean caughtLater(final String type, final List<SyntaxNode> later) {
    final List<String> ancestors = ancestors(type);
    for (final SyntaxNode clause : later) {
      final Matcher matcher = CAUGHT.matcher(SyntaxWalk.text(clause));
      if (matcher.find() && ancestors.contains(simpleName(matcher.group(2)))) {
        return true;
      }
    }
    return false;
  }

  private static List<String> ancestors(final String type) {
    final List<String> chain = new ArrayList<>();
    String current = type;
    chain.add(current);
    while (!THROWABLE.equals(current)) {
      current = PARENTS.getOrDefault(current, EXCEPTION);
      chain.add(current);
    }
    return chain;
  }

  private static String simpleName(final String type) {
    return type.substring(type.lastIndexOf('.') + 1);
  }
}
