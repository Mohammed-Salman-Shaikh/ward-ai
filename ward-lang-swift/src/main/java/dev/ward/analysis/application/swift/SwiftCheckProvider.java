package dev.ward.analysis.application.swift;

import dev.ward.analysis.application.rule.CheckFactory;
import dev.ward.analysis.application.rule.CheckProvider;
import dev.ward.analysis.application.rule.TomlValues;
import dev.ward.analysis.domain.rule.RuleConfigurationException;
import dev.ward.analysis.domain.rule.check.ConstructorGroupCheck;
import dev.ward.analysis.domain.rule.check.DocSummaryCheck;
import dev.ward.analysis.domain.rule.check.ImportSortCheck;
import dev.ward.analysis.domain.rule.check.JavadocMethodCheck;
import dev.ward.analysis.domain.rule.check.VariableDistanceCheck;
import dev.ward.analysis.domain.swift.SwiftAnonymousArgumentCheck;
import dev.ward.analysis.domain.swift.SwiftAsyncWithoutAwaitCheck;
import dev.ward.analysis.domain.swift.SwiftClosureParameterPositionCheck;
import dev.ward.analysis.domain.swift.SwiftFinalTestCaseCheck;
import dev.ward.analysis.domain.swift.SwiftHiddenFieldCheck;
import dev.ward.analysis.domain.swift.SwiftNoMagicNumbersCheck;
import dev.ward.analysis.domain.swift.SwiftParameterAlignmentCheck;
import dev.ward.analysis.domain.swift.SwiftRightCurlyCheck;
import dev.ward.analysis.domain.swift.SwiftSortedEnumCasesCheck;
import dev.ward.analysis.domain.swift.SwiftSwitchCaseOnNewlineCheck;
import dev.ward.analysis.domain.swift.SwiftUnusedParameterCheck;
import dev.ward.analysis.domain.swift.SwiftWeakRandomCheck;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The declarative checks that only Swift rules use: the style checks of declarations, parameters
 * and imports, and the whole-run unused-definition check, which the engine reports after every file
 * is summarized.
 */
public final class SwiftCheckProvider implements CheckProvider {
  private static final String MESSAGE = "message";

  @Override
  public Map<String, CheckFactory> checks() {
    final Map<String, CheckFactory> checks = new LinkedHashMap<>();
    declarationChecks(checks);
    layoutChecks(checks);
    literalChecks(checks);
    return Map.copyOf(checks);
  }

  private static void declarationChecks(final Map<String, CheckFactory> checks) {
    checks.put(
        "swift-constructor-group",
        toml -> new ConstructorGroupCheck(TomlValues.required(toml, MESSAGE))
    );
    checks.put(
        "swift-async-without-await",
        toml -> new SwiftAsyncWithoutAwaitCheck(TomlValues.required(toml, MESSAGE))
    );
    checks.put(
        "swift-final-test-case",
        toml -> new SwiftFinalTestCaseCheck(TomlValues.required(toml, MESSAGE))
    );
    checks.put(
        "swift-hidden-field",
        toml -> new SwiftHiddenFieldCheck(TomlValues.required(toml, MESSAGE))
    );
    checks.put(
        "swift-import-sort",
        toml -> new ImportSortCheck(TomlValues.required(toml, MESSAGE))
    );
    checks.put(
        "swift-javadoc-method",
        toml -> new JavadocMethodCheck(TomlValues.required(toml, MESSAGE))
    );
    checks.put(
        "swift-doc-summary",
        toml -> new DocSummaryCheck(TomlValues.required(toml, MESSAGE))
    );
    checks.put(
        "swift-parameter-alignment",
        toml -> new SwiftParameterAlignmentCheck(TomlValues.required(toml, MESSAGE))
    );
    checks.put(
        "swift-anonymous-argument-in-multiline-closure",
        toml -> new SwiftAnonymousArgumentCheck(TomlValues.required(toml, MESSAGE))
    );
  }

  private static void layoutChecks(final Map<String, CheckFactory> checks) {
    checks.put(
        "swift-sorted-enum-cases",
        toml -> new SwiftSortedEnumCasesCheck(TomlValues.required(toml, MESSAGE))
    );
    checks.put(
        "swift-switch-case-on-newline",
        toml -> new SwiftSwitchCaseOnNewlineCheck(TomlValues.required(toml, MESSAGE))
    );
    checks.put(
        "swift-closure-parameter-position",
        toml -> new SwiftClosureParameterPositionCheck(TomlValues.required(toml, MESSAGE))
    );
    checks.put(
        "swift-right-curly",
        toml -> new SwiftRightCurlyCheck(TomlValues.required(toml, MESSAGE))
    );
    checks.put("swift-unused-definition", toml -> root -> List.of());
    checks.put(
        "swift-unused-parameter",
        toml -> new SwiftUnusedParameterCheck(TomlValues.required(toml, MESSAGE))
    );
    checks.put(
        "swift-weak-random",
        toml -> new SwiftWeakRandomCheck(TomlValues.required(toml, MESSAGE))
    );
    checks.put(
        "swift-variable-distance",
        toml ->
            new VariableDistanceCheck(
                TomlValues.integer(toml, "max"),
                TomlValues.required(toml, MESSAGE)
            )
    );
  }

  private static void literalChecks(final Map<String, CheckFactory> checks) {
    checks.put(
        "swift-no-magic-numbers",
        toml ->
            new SwiftNoMagicNumbersCheck(
                numbers(TomlValues.strings(toml, "ignore-numbers")),
                TomlValues.strings(toml, "test-parent-classes"),
                TomlValues.required(toml, MESSAGE)
            )
    );
  }

  private static Set<Double> numbers(final Set<String> entries) {
    final Set<Double> numbers = new HashSet<>();
    for (final String entry : entries) {
      try {
        numbers.add(Double.valueOf(entry));
      } catch (NumberFormatException malformed) {
        throw new RuleConfigurationException(
            "'ignore-numbers' entry '" + entry + "' is not a number",
            malformed
        );
      }
    }
    return numbers;
  }
}
