package dev.ward.analysis.frontend.antlr.swift;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.antlr.v4.runtime.TokenStream;
import org.antlr.v4.runtime.atn.ATN;
import org.antlr.v4.runtime.atn.ATNState;
import org.antlr.v4.runtime.atn.ActionTransition;
import org.antlr.v4.runtime.atn.BasicBlockStartState;
import org.antlr.v4.runtime.atn.DecisionState;
import org.antlr.v4.runtime.atn.EpsilonTransition;
import org.antlr.v4.runtime.atn.RuleTransition;
import org.antlr.v4.runtime.atn.StarBlockStartState;
import org.antlr.v4.runtime.atn.StarLoopEntryState;
import org.antlr.v4.runtime.atn.Transition;

/**
 * Decides some decisions of the Swift grammar from the first tokens, where the adaptive prediction
 * of ANTLR reads on to the end of the class or of the block (#880). That prediction checks the
 * predicates of {@link SwiftLookahead} only once two alternatives meet again, so while both
 * readings of a statement stay possible it follows them to the end of the construct, once for every
 * statement, and its memory grows with it:
 *
 * <ul>
 *   <li>a statement that {@link SwiftLookahead#isExpressionStatement} excludes from the expression
 *       alternative, such as {@code final class Name} or {@code if}, is the declaration or the
 *       branch statement it starts, when the modifier and the name after it share a line;
 *   <li>a {@code <} attached to a name opens its generic arguments when the tokens up to the
 *       matching {@code >} on the same line can be types and a call, a member, a closing bracket, a
 *       separator or the end of the line follows, as in {@code TestObserver<Bool, Never>()}; this
 *       is the rule of the Swift compiler;
 *   <li>a {@code (} on the line of the postfix expression before it continues that expression
 *       with a call, as in {@code ViewModel()}, since no statement or member starts there.
 *   <li>a {@code ->} where an optional function result may start is that result: nothing else can
 *       follow a function signature with an arrow, but the adaptive prediction read the exit
 *       alternative on to the end of the file once for every function (#934).
 * </ul>
 *
 * <p>Every other decision, and every other token, is left to the adaptive prediction.
 */
final class SwiftQuickPrediction {
  /** No quick answer: the adaptive prediction decides. */
  static final int UNDECIDED = 0;

  private static final int NO_RULE = -1;

  /** An optional block chooses between its content and the way past it. */
  private static final int OPTIONAL_ALTERNATIVES = 2;

  /** The rules {@code statement} and {@code statement__next}. */
  private static final int STATEMENT_RULES = 2;
  private static final Set<String> BRANCH_KEYWORDS = Set.of("if", "switch");
  private static final Set<Integer> POSTFIX_RULES =
      Set.of(
          SwiftParser.RULE_postfix_expression,
          SwiftParser.RULE_postfix_expression__next,
          SwiftParser.RULE_postfix_expression__condition
      );

  /** The alternative that enters the generic argument clause, by decision. */
  private final Map<Integer, Integer> genericArguments;

  /** The alternative that enters an optional function result, by decision. */
  private final Map<Integer, Integer> results;

  /** The alternative that enters the loop of the postfix expression rules, by decision. */
  private final Map<Integer, Integer> postfixLoops;

  /** The alternatives of the statement decisions, by decision. */
  private final Map<Integer, StatementAlternatives> statements;

  /**
   * Reads the decisions from the ATN of the Swift parser, so a change to the grammar cannot shift
   * them.
   *
   * @param atn the ATN of the Swift parser
   */
  SwiftQuickPrediction(final ATN atn) {
    final Map<Integer, Integer> generic = new HashMap<>();
    final Map<Integer, Integer> loops = new HashMap<>();
    final Map<Integer, Integer> resultDecisions = new HashMap<>();
    final Map<Integer, StatementAlternatives> statementDecisions = new HashMap<>();
    for (final DecisionState state : atn.decisionToState) {
      final int alternative = genericAlternative(state);
      if (alternative != UNDECIDED) {
        generic.put(state.decision, alternative);
      }
      final int result = optionalAlternative(state, SwiftParser.RULE_function_result);
      if (result != UNDECIDED) {
        resultDecisions.put(state.decision, result);
      }
      final int enter = postfixLoopEntry(state);
      if (enter != UNDECIDED) {
        loops.put(state.decision, enter);
      }
      statementAlternatives(state)
          .ifPresent(found -> statementDecisions.put(state.decision, found));
    }
    this.genericArguments = Map.copyOf(generic);
    this.results = Map.copyOf(resultDecisions);
    this.postfixLoops = Map.copyOf(loops);
    this.statements = Map.copyOf(statementDecisions);
  }

  /** Tells whether every kind of decision this class answers was found in the ATN. */
  boolean complete() {
    return !genericArguments.isEmpty()
        && !results.isEmpty()
        && postfixLoops.size() == POSTFIX_RULES.size()
        && statements.size() == STATEMENT_RULES;
  }

  /**
   * Answers a decision when its first tokens settle it.
   *
   * @param decision the decision number
   * @param input the tokens, positioned at the decision
   * @return the alternative, or {@link #UNDECIDED}
   */
  int predict(final int decision, final TokenStream input) {
    final Integer enter = genericArguments.get(decision);
    if (enter != null) {
      return SwiftGenericArguments.opens(input) ? enter : UNDECIDED;
    }
    final Integer result = results.get(decision);
    if (result != null) {
      return SwiftSupport.isOperator(input, "->") ? result : UNDECIDED;
    }
    final Integer loop = postfixLoops.get(decision);
    if (loop != null) {
      return input.LA(1) == SwiftParser.LPAREN && SwiftLookahead.isOnSameLine(input)
          ? loop
          : UNDECIDED;
    }
    final StatementAlternatives statement = statements.get(decision);
    return statement == null ? UNDECIDED : statement.predict(input);
  }

  /** The alternative of an optional block that starts with a generic argument clause. */
  private static int genericAlternative(final DecisionState state) {
    return optionalAlternative(state, SwiftParser.RULE_generic_argument_clause);
  }

  /** The alternative of an optional block that starts by calling {@code rule}. */
  private static int optionalAlternative(final DecisionState state, final int rule) {
    if (!(state instanceof BasicBlockStartState)
        || state.getNumberOfTransitions() != OPTIONAL_ALTERNATIVES) {
      return UNDECIDED;
    }
    for (int alt = 0; alt < state.getNumberOfTransitions(); alt++) {
      if (firstCall(state.transition(alt).target) == rule) {
        return alt + 1;
      }
    }
    return UNDECIDED;
  }

  /** The alternative of the loop of a postfix expression rule that reads one more suffix. */
  private static int postfixLoopEntry(final DecisionState state) {
    if (!(state instanceof StarLoopEntryState loop)
        || !loop.isPrecedenceDecision
        || !POSTFIX_RULES.contains(state.ruleIndex)) {
      return UNDECIDED;
    }
    for (int alt = 0; alt < state.getNumberOfTransitions(); alt++) {
      if (state.transition(alt).target instanceof StarBlockStartState) {
        return alt + 1;
      }
    }
    return UNDECIDED;
  }

  private static Optional<StatementAlternatives> statementAlternatives(final DecisionState state) {
    if (state.ruleIndex != SwiftParser.RULE_statement
        && state.ruleIndex != SwiftParser.RULE_statement__next) {
      return Optional.empty();
    }
    int declaration = UNDECIDED;
    int branch = UNDECIDED;
    for (int alt = 0; alt < state.getNumberOfTransitions(); alt++) {
      final int rule = firstCall(state.transition(alt).target);
      if (rule == SwiftParser.RULE_declaration) {
        declaration = alt + 1;
      } else if (rule == SwiftParser.RULE_branch_statement) {
        branch = alt + 1;
      }
    }
    return declaration == UNDECIDED || branch == UNDECIDED
        ? Optional.empty()
        : Optional.of(new StatementAlternatives(declaration, branch));
  }

  /** Returns the rule that {@code start} calls before it reads a token or makes a choice. */
  private static int firstCall(final ATNState start) {
    ATNState state = start;
    while (state.getNumberOfTransitions() == 1) {
      final Transition only = state.transition(0);
      if (only instanceof RuleTransition call) {
        return call.ruleIndex;
      }
      if (!(only instanceof EpsilonTransition || only instanceof ActionTransition)) {
        return NO_RULE;
      }
      state = only.target;
    }
    return NO_RULE;
  }

  /**
   * The declaration and branch alternatives of a statement decision.
   *
   * @param declaration the alternative that reads a declaration
   * @param branch the alternative that reads a branch statement
   */
  private record StatementAlternatives(int declaration, int branch) {
    int predict(final TokenStream input) {
      if (SwiftLookahead.isExpressionStatement(input)) {
        return UNDECIDED;
      }
      if (BRANCH_KEYWORDS.contains(input.LT(1).getText())) {
        return branch;
      }
      // a modifier alone on its line is left to the adaptive prediction and its error recovery
      return input.LT(1).getLine() == input.LT(2).getLine() ? declaration : UNDECIDED;
    }
  }
}
