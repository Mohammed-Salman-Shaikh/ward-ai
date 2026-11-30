package dev.ward.domain.config;

import java.util.List;

/**
 * The options of a {@code dependency-trust} check.
 *
 * @param minimumAgeDays how many days old a resolved version must be; {@code 0} turns the age rule
 *     off
 * @param internal the package names that no public registry holds: an exact name, or a prefix
 *     ending in {@code *} such as {@code @company/*}
 */
public record DependencyTrustOptions(int minimumAgeDays, List<String> internal) {
  /** The default minimum age, in days. */
  public static final int DEFAULT_MINIMUM_AGE_DAYS = 2;

  /** Copies the internal names. */
  public DependencyTrustOptions {
    internal = List.copyOf(internal);
  }

  /** The options of a check that sets none. */
  public static DependencyTrustOptions defaults() {
    return new DependencyTrustOptions(DEFAULT_MINIMUM_AGE_DAYS, List.of());
  }

  /** Returns whether {@code name} is listed as internal. */
  public boolean isInternal(final String name) {
    return internal.stream()
        .anyMatch(
            entry ->
                entry.endsWith("*")
                    ? name.startsWith(entry.substring(0, entry.length() - 1))
                    : name.equals(entry)
        );
  }
}
