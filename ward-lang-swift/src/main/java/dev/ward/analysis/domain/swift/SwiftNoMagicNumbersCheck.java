package dev.ward.analysis.domain.swift;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import dev.ward.analysis.domain.rule.check.RuleCheck;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Reports each numeric literal that is not a named constant, like SwiftLint's {@code
 * no_magic_numbers}. The numbers 0, 1 and 100 and the numbers of {@code ignore-numbers} are never
 * reported. A literal that is the whole value of an initializer, an operand of a range that is,
 * an operand of a shift, a component of a {@code UIColor} or {@code #colorLiteral}, and the raw
 * value of an enum case are left alone, as are tuples of plain literals bound to a pattern, the
 * body of {@code #Preview}, and test code: XCTest classes (and their extensions in the same file)
 * and Swift Testing suites and {@code @Test} functions.
 *
 * <p>shortcut: operator precedence is the standard library's (see {@link SwiftOperatorFold}), and
 * a cast with {@code as} or {@code is} is left out of the fold; an extension of a test class that
 * another file declares is reported.
 */
public final class SwiftNoMagicNumbersCheck implements RuleCheck {
  private static final Set<Double> BUILT_IN = Set.of(0.0, 1.0, 100.0);
  private static final Set<String> BUILT_IN_TEST_PARENTS = Set.of("QuickSpec", "XCTestCase");

  private final Set<Double> allowed;
  private final Set<String> testParents;
  private final String message;

  /**
   * Creates the check.
   *
   * @param ignoreNumbers the numbers that are never reported, besides 0, 1 and 100
   * @param testParentClasses the base classes of test cases, besides {@code XCTestCase} and {@code
   *     QuickSpec}
   * @param message the message of each finding; {@code {value}} is the literal as written
   */
  public SwiftNoMagicNumbersCheck(
      final Set<Double> ignoreNumbers,
      final Set<String> testParentClasses,
      final String message
  ) {
    this.allowed = new HashSet<>(BUILT_IN);
    this.allowed.addAll(ignoreNumbers);
    this.testParents = new HashSet<>(BUILT_IN_TEST_PARENTS);
    this.testParents.addAll(testParentClasses);
    this.message = message;
  }

  @Override
  public List<RuleMatch> matches(final SyntaxNode root) {
    final SwiftTestSuites suites = new SwiftTestSuites(root, testParents);
    return new SwiftMagicNumberScan(allowed, message, suites).run(root);
  }
}
