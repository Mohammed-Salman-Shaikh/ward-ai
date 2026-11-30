package dev.ward.infrastructure.rule;

import dev.ward.analysis.application.rule.TomlValues;
import dev.ward.analysis.domain.ir.Confidence;
import dev.ward.analysis.domain.rule.RuleConfigurationException;
import dev.ward.analysis.domain.rule.check.RuleCheck;
import dev.ward.analysis.domain.rule.check.TaintCheck;
import java.util.Optional;
import org.tomlj.TomlParseResult;

/**
 * Builds the {@code taint} check of a rule body from its {@code specs}, {@code message}, {@code
 * min-confidence} and {@code scope} keys.
 */
final class TaintCheckFactory {
  private static final String MIN_CONFIDENCE = "min-confidence";

  private TaintCheckFactory() {}

  static RuleCheck create(final TomlParseResult toml) {
    return new TaintCheck(
        TaintSpecFiles.load(SpecPaths.of(toml, "specs")),
        TomlValues.required(toml, "message"),
        minConfidence(toml),
        "server".equals(toml.getString("scope"))
    );
  }

  /** The {@code min-confidence} of a taint body: {@code proven} unless it says {@code possible}. */
  private static Confidence minConfidence(final TomlParseResult toml) {
    final String key = Optional.ofNullable(toml.getString(MIN_CONFIDENCE))
        .orElse(Confidence.PROVEN.key());
    return Confidence.byKey(key)
        .orElseThrow(
            () ->
                new RuleConfigurationException(
                    "'" + MIN_CONFIDENCE + "' must be proven or possible, not '" + key + "'"
                )
        );
  }
}
