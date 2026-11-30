package dev.ward.analysis.domain.swift;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Folds the flat operand and operator sequence of a Swift expression by the precedence of the
 * standard operators, so a check can ask which operator an operand belongs to. Operand {@code i}
 * has node id {@code i}; operator {@code j} has node id {@code operands + j}.
 *
 * <p>shortcut: only the standard library's operators have their own precedence and a custom
 * operator gets the default one, so a project operator declared with another precedence group
 * folds differently; read {@code precedencegroup} declarations if a corpus shows a difference.
 */
final class SwiftOperatorFold {
  private static final int ASSIGNMENT = 1;
  private static final int TERNARY = 2;
  private static final int DISJUNCTION = 3;
  private static final int CONJUNCTION = 4;
  private static final int COMPARISON = 5;
  private static final int NIL_COALESCING = 6;
  private static final int RANGE = 7;
  private static final int ADDITION = 8;
  private static final int MULTIPLICATION = 9;
  private static final int SHIFT = 10;
  private static final int DEFAULT = 11;
  private static final String TERNARY_OPERATOR = "?:";
  private static final String ASSIGN = "=";
  private static final Map<String, Integer> LEVELS =
      Map.ofEntries(
          Map.entry("||", DISJUNCTION),
          Map.entry("&&", CONJUNCTION),
          Map.entry("<", COMPARISON),
          Map.entry("<=", COMPARISON),
          Map.entry(">", COMPARISON),
          Map.entry(">=", COMPARISON),
          Map.entry("==", COMPARISON),
          Map.entry("!=", COMPARISON),
          Map.entry("===", COMPARISON),
          Map.entry("!==", COMPARISON),
          Map.entry("~=", COMPARISON),
          Map.entry("??", NIL_COALESCING),
          Map.entry("...", RANGE),
          Map.entry("..<", RANGE),
          Map.entry("+", ADDITION),
          Map.entry("-", ADDITION),
          Map.entry("&+", ADDITION),
          Map.entry("&-", ADDITION),
          Map.entry("|", ADDITION),
          Map.entry("^", ADDITION),
          Map.entry("*", MULTIPLICATION),
          Map.entry("/", MULTIPLICATION),
          Map.entry("%", MULTIPLICATION),
          Map.entry("&", MULTIPLICATION),
          Map.entry("&*", MULTIPLICATION),
          Map.entry("<<", SHIFT),
          Map.entry(">>", SHIFT),
          Map.entry("&<<", SHIFT),
          Map.entry("&>>", SHIFT)
      );
  private static final Set<String> RIGHT_ASSOCIATIVE = Set.of("??", TERNARY_OPERATOR, ASSIGN);

  private final List<String> operators;
  private final int[] parents;
  private final int root;

  /**
   * Folds {@code operators}, the n-1 operators between n operands.
   *
   * @param operators the text of each operator, {@code ?:} for the conditional operator
   */
  SwiftOperatorFold(final List<String> operators) {
    this.operators = List.copyOf(operators);
    final int operands = operators.size() + 1;
    this.parents = new int[2 * operands - 1];
    Arrays.fill(parents, -1);
    this.root = fold(operands);
  }

  private int fold(final int operands) {
    final Deque<Integer> output = new ArrayDeque<>();
    final Deque<Integer> pending = new ArrayDeque<>();
    output.push(0);
    for (int index = 0; index < operators.size(); index++) {
      while (!pending.isEmpty() && binds(pending.peek(), index)) {
        reduce(output, pending, operands);
      }
      pending.push(index);
      output.push(index + 1);
    } while (!pending.isEmpty()) {
      reduce(output, pending, operands);
    }
    return output.peek();
  }

  private boolean binds(final int earlier, final int later) {
    final int before = level(operators.get(earlier));
    final int after = level(operators.get(later));
    return before > after
        || before == after && !RIGHT_ASSOCIATIVE.contains(operators.get(later));
  }

  private void reduce(final Deque<Integer> output, final Deque<Integer> pending, final int count) {
    final int operator = count + pending.pop();
    final int right = output.pop();
    final int left = output.pop();
    parents[left] = operator;
    parents[right] = operator;
    output.push(operator);
  }

  private static int level(final String operator) {
    if (TERNARY_OPERATOR.equals(operator)) {
      return TERNARY;
    }
    final Integer known = LEVELS.get(operator);
    if (known != null) {
      return known;
    }
    return isAssignment(operator) ? ASSIGNMENT : DEFAULT;
  }

  private static boolean isAssignment(final String operator) {
    return operator.endsWith(ASSIGN) && !operator.startsWith(ASSIGN);
  }

  /** Returns the text of the operator that operand {@code index} belongs to, or null. */
  String operatorOf(final int index) {
    final int parent = parents[index];
    return parent < 0 ? null : operators.get(parent - (operators.size() + 1));
  }

  /** Returns whether the operator that operand {@code index} belongs to is the whole fold. */
  boolean belongsToRoot(final int index) {
    return parents[index] >= 0 && parents[index] == root;
  }
}
