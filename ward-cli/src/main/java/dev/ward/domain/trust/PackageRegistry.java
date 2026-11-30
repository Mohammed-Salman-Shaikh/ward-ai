package dev.ward.domain.trust;

import dev.ward.domain.dependency.Ecosystem;
import java.time.Instant;
import java.util.Optional;

/** Outbound port for the metadata a public package registry holds about a package name. */
public interface PackageRegistry {
  /** Returns the ecosystem whose registry this port reads. */
  Ecosystem ecosystem();

  /**
   * Returns why this registry cannot answer for {@code name}, or empty when it can: a SwiftPM
   * package on a Git host whose tag dates the registry does not read is such a name. A package it
   * cannot answer for is reported as not checked, never as trusted and never as unknown.
   */
  default Optional<String> unsupported(final String name) {
    return Optional.empty();
  }

  /**
   * Returns whether the registry knows {@code name}.
   *
   * @throws RegistryUnavailableException if the registry cannot be asked or answers unexpectedly
   */
  boolean exists(String name);

  /**
   * Returns when {@code version} of {@code name} was published, or empty when the registry does not
   * know the package or the version.
   *
   * @throws RegistryUnavailableException if the registry cannot be asked or answers unexpectedly
   */
  Optional<Instant> publishedAt(String name, String version);
}
