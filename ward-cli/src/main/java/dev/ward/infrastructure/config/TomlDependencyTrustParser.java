package dev.ward.infrastructure.config;

import dev.ward.domain.config.DependencyTrustOptions;
import dev.ward.domain.config.WardException;
import dev.ward.domain.gate.SupportedQualityGates;
import java.util.ArrayList;
import java.util.List;
import org.tomlj.TomlArray;
import org.tomlj.TomlTable;

/**
 * Parses {@code minimum-age-days} and {@code internal} of a {@code dependency-trust} check and
 * rejects them on any other check.
 */
final class TomlDependencyTrustParser {
  private static final String AGE = "minimum-age-days";
  private static final String INTERNAL = "internal";

  private TomlDependencyTrustParser() {}

  static DependencyTrustOptions parse(final String where, final String type, final TomlTable gate) {
    if (!SupportedQualityGates.DEPENDENCY_TRUST.equals(type)) {
      rejectOn(where, gate, AGE);
      rejectOn(where, gate, INTERNAL);
      return null;
    }
    return new DependencyTrustOptions(age(where, gate), internal(where, gate));
  }

  private static void rejectOn(final String where, final TomlTable gate, final String key) {
    if (gate.contains(key)) {
      throw new WardException(
          "'" + where + "." + key + "' is only supported for the dependency-trust check"
      );
    }
  }

  private static int age(final String where, final TomlTable gate) {
    if (!gate.contains(AGE)) {
      return DependencyTrustOptions.DEFAULT_MINIMUM_AGE_DAYS;
    }
    final Long value = gate.isLong(AGE) ? gate.getLong(AGE) : null;
    if (value == null || value < 0 || value > Integer.MAX_VALUE) {
      throw new WardException(
          "'" + where + "." + AGE + "' must be a whole number of days, 0 or more"
      );
    }
    return value.intValue();
  }

  private static List<String> internal(final String where, final TomlTable gate) {
    if (!gate.contains(INTERNAL)) {
      return List.of();
    }
    final String key = where + "." + INTERNAL;
    final TomlArray array = gate.isArray(INTERNAL) ? gate.getArray(INTERNAL) : null;
    if (array == null) {
      throw new WardException("'" + key + "' must be an array of package names");
    }
    final List<String> names = new ArrayList<>();
    for (int i = 0; i < array.size(); i++) {
      final String name = array.isString(i) ? array.getString(i) : null;
      if (name == null || name.isBlank()) {
        throw new WardException("'" + key + "' must contain only non-blank strings");
      }
      names.add(name.strip());
    }
    return names;
  }
}
