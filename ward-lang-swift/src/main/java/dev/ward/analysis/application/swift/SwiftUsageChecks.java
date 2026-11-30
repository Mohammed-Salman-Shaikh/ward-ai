package dev.ward.analysis.application.swift;

import dev.ward.analysis.application.rule.CheckFactory;
import dev.ward.analysis.application.rule.TomlValues;
import dev.ward.analysis.domain.swift.SwiftOrphanedDocCommentCheck;
import dev.ward.analysis.domain.swift.SwiftRedundantSendableCheck;
import dev.ward.analysis.domain.swift.SwiftRedundantVoidReturnCheck;
import dev.ward.analysis.domain.swift.SwiftStaticOverFinalClassCheck;
import dev.ward.analysis.domain.swift.SwiftTypeContentsOrderCheck;
import dev.ward.analysis.domain.swift.SwiftTypesafeArrayInitCheck;
import dev.ward.analysis.domain.swift.SwiftUnneededOverrideCheck;
import dev.ward.analysis.domain.swift.SwiftUnneededSynthesizedInitializerCheck;
import dev.ward.analysis.domain.swift.SwiftUnusedClosureParameterCheck;
import dev.ward.analysis.domain.swift.SwiftUnusedSetterValueCheck;
import dev.ward.analysis.domain.swift.SwiftValidIbinspectableCheck;
import dev.ward.analysis.domain.swift.SwiftVoidFunctionInTernaryCheck;
import java.util.LinkedHashMap;
import java.util.Map;

/** The lint checks of unused, redundant and misplaced Swift code. */
final class SwiftUsageChecks {
  private static final String MESSAGE = "message";

  private SwiftUsageChecks() {}

  /** The factory of each check, by the name a rule body gives it. */
  static Map<String, CheckFactory> checks() {
    final Map<String, CheckFactory> checks = new LinkedHashMap<>();
    checks.put(
        "swift-unused-closure-parameter",
        toml -> new SwiftUnusedClosureParameterCheck(TomlValues.required(toml, MESSAGE))
    );
    checks.put(
        "swift-orphaned-doc-comment",
        toml -> new SwiftOrphanedDocCommentCheck(TomlValues.required(toml, MESSAGE))
    );
    checks.put(
        "swift-redundant-sendable",
        toml -> new SwiftRedundantSendableCheck(TomlValues.required(toml, MESSAGE))
    );
    checks.put(
        "swift-redundant-void-return",
        toml -> new SwiftRedundantVoidReturnCheck(TomlValues.required(toml, MESSAGE))
    );
    checks.put(
        "swift-static-over-final-class",
        toml -> new SwiftStaticOverFinalClassCheck(TomlValues.required(toml, MESSAGE))
    );
    checks.put(
        "swift-type-contents-order",
        toml -> new SwiftTypeContentsOrderCheck(TomlValues.required(toml, MESSAGE))
    );
    checks.put(
        "swift-typesafe-array-init",
        toml -> new SwiftTypesafeArrayInitCheck(TomlValues.required(toml, MESSAGE))
    );
    checks.put(
        "swift-unneeded-override",
        toml -> new SwiftUnneededOverrideCheck(TomlValues.required(toml, MESSAGE))
    );
    checks.put(
        "swift-unneeded-synthesized-initializer",
        toml -> new SwiftUnneededSynthesizedInitializerCheck(TomlValues.required(toml, MESSAGE))
    );
    checks.put(
        "swift-unused-setter-value",
        toml -> new SwiftUnusedSetterValueCheck(TomlValues.required(toml, MESSAGE))
    );
    checks.put(
        "swift-valid-ibinspectable",
        toml -> new SwiftValidIbinspectableCheck(TomlValues.required(toml, MESSAGE))
    );
    checks.put(
        "swift-void-function-in-ternary",
        toml -> new SwiftVoidFunctionInTernaryCheck(TomlValues.required(toml, MESSAGE))
    );
    return checks;
  }
}
