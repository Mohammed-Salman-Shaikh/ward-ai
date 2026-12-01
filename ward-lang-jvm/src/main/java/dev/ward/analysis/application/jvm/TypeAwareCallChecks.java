package dev.ward.analysis.application.jvm;

import static java.util.Map.entry;

import dev.ward.analysis.application.rule.CheckFactory;
import dev.ward.analysis.application.rule.TomlValues;
import dev.ward.analysis.domain.rule.check.CallMatchCheck;
import dev.ward.analysis.domain.rule.check.CallMatchContext;
import dev.ward.analysis.domain.rule.check.ConditionalPromotionCheck;
import dev.ward.analysis.domain.rule.check.ConstantOverflowCheck;
import dev.ward.analysis.domain.rule.check.IgnoredPureCallCheck;
import dev.ward.analysis.domain.rule.check.IncompatibleArgumentCheck;
import dev.ward.analysis.domain.rule.check.ReferenceEqualityCheck;
import dev.ward.analysis.domain.rule.check.SynchronizedOnTypeCheck;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.tomlj.TomlParseResult;

/** The checks of the Java rules that match calls and operand types by the type facts of a file. */
final class TypeAwareCallChecks {
  private static final String MESSAGE = "message";
  private static final String TYPES = "types";
  private static final int NAME = 0;
  private static final int ARITY = 1;
  private static final int SOURCE = 2;
  private static final int VALUE = 3;

  private TypeAwareCallChecks() {}

  /** The checks this class provides, by name. */
  static Map<String, CheckFactory> checks() {
    return Map.ofEntries(
        entry("call-match", TypeAwareCallChecks::callMatch),
        entry(
            "ignored-pure-call",
            toml -> new IgnoredPureCallCheck(callMatch(toml), TomlValues.required(toml, MESSAGE))
        ),
        entry("incompatible-argument", TypeAwareCallChecks::incompatibleArgument),
        entry(
            "conditional-promotion",
            toml -> new ConditionalPromotionCheck(TomlValues.required(toml, MESSAGE))
        ),
        entry(
            "constant-overflow",
            toml -> new ConstantOverflowCheck(TomlValues.required(toml, MESSAGE))
        ),
        entry(
            "reference-equality",
            toml ->
                new ReferenceEqualityCheck(
                    TomlValues.strings(toml, TYPES),
                    TomlValues.required(toml, MESSAGE)
                )
        ),
        entry(
            "synchronized-on-type",
            toml ->
                new SynchronizedOnTypeCheck(
                    TomlValues.strings(toml, TYPES),
                    TomlValues.required(toml, MESSAGE)
                )
        )
    );
  }

  /**
   * Reads each {@code methods} entry {@code name/arity:source:value}, a source being {@code r0} or
   * {@code a0}. An entry may end with {@code @key}, naming the body key that lists the only
   * declaring types it applies to.
   */
  private static IncompatibleArgumentCheck incompatibleArgument(final TomlParseResult toml) {
    final List<IncompatibleArgumentCheck.Entry> entries = new ArrayList<>();
    for (final String text : TomlValues.strings(toml, "methods")) {
      final String[] scoped = text.split("@");
      final String[] parts = scoped[0].split("[/:]");
      entries.add(
          new IncompatibleArgumentCheck.Entry(
              parts[NAME],
              Integer.parseInt(parts[ARITY]),
              parts[SOURCE].startsWith("r"),
              Integer.parseInt(parts[SOURCE].substring(1)),
              Integer.parseInt(parts[VALUE]),
              scoped.length > 1 ? TomlValues.strings(toml, scoped[1]) : Set.of()
          )
      );
    }
    return new IncompatibleArgumentCheck(
        TomlValues.strings(toml, "declaring-types"),
        entries,
        TomlValues.required(toml, MESSAGE)
    );
  }

  private static CallMatchCheck callMatch(final TomlParseResult toml) {
    final CallMatchCheck.Criteria criteria =
        new CallMatchCheck.Criteria(
            TomlValues.optionalStrings(toml, "declaring-types"),
            TomlValues.optionalStrings(toml, "names"),
            TomlValues.optionalStrings(toml, "receiver-types"),
            toml.getBoolean("receiver-array", () -> false),
            Pattern.compile(toml.getString("text", () -> "")),
            Pattern.compile(toml.getString("spaced-text", () -> "")),
            toml.getBoolean("ignored", () -> false),
            TomlValues.optionalStrings(toml, "argument-types"),
            TomlValues.optionalStrings(toml, "any-argument-types"),
            toml.getBoolean("argument-primitive-array", () -> false)
        );
    final CallMatchContext context =
        new CallMatchContext(
            TomlValues.optionalStrings(toml, "inside"),
            TomlValues.optionalStrings(toml, "not-inside")
        );
    return new CallMatchCheck(criteria, context, TomlValues.required(toml, MESSAGE));
  }
}
