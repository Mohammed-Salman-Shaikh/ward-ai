package dev.ward.infrastructure.trust;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.Optional;

/** Reads the timestamps that registries write: ISO 8601 with {@code Z} or a numeric offset. */
public final class RegistryTimes {
  private RegistryTimes() {}

  /** Returns the instant of an ISO 8601 text, or empty when {@code value} is not one. */
  public static Optional<Instant> parse(final Object value) {
    if (!(value instanceof String text)) {
      return Optional.empty();
    }
    try {
      return Optional.of(OffsetDateTime.parse(text).toInstant());
    } catch (DateTimeParseException e) {
      return Optional.empty();
    }
  }
}
