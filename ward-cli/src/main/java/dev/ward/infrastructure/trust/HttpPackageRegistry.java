package dev.ward.infrastructure.trust;

import dev.ward.domain.dependency.Ecosystem;
import dev.ward.domain.json.JsonCodec;
import dev.ward.domain.json.JsonCodecException;
import dev.ward.domain.trust.PackageRegistry;
import dev.ward.domain.trust.RegistryUnavailableException;
import java.net.URI;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A registry read over HTTP: one document per package name, reduced to the publication time of each
 * version and kept for the life of this instance, so a run asks about a name once.
 */
public abstract class HttpPackageRegistry implements PackageRegistry {
  private final Ecosystem ecosystem;
  private final RegistryHttp http;
  private final JsonCodec codec;
  private final Map<String, Optional<Map<String, Instant>>> releases = new ConcurrentHashMap<>();

  /** Creates a registry of {@code ecosystem} read through {@code http}. */
  protected HttpPackageRegistry(
      final Ecosystem ecosystem,
      final RegistryHttp http,
      final JsonCodec codec
  ) {
    this.ecosystem = ecosystem;
    this.http = http;
    this.codec = codec;
  }

  /** Returns the address of the document of {@code name}. */
  protected abstract URI uri(String name);

  /** Returns the publication time of each version in the parsed document. */
  protected abstract Map<String, Instant> published(Map<?, ?> document);

  @Override
  public final Ecosystem ecosystem() {
    return ecosystem;
  }

  @Override
  public final boolean exists(final String name) {
    return releases(name).isPresent();
  }

  @Override
  public final Optional<Instant> publishedAt(final String name, final String version) {
    return releases(name).map(known -> known.get(version));
  }

  private Optional<Map<String, Instant>> releases(final String name) {
    return releases.computeIfAbsent(name, this::load);
  }

  private Optional<Map<String, Instant>> load(final String name) {
    return http.get(uri(name)).map(this::parse);
  }

  private Map<String, Instant> parse(final String body) {
    try {
      return published(codec.fromJson(body, Map.class));
    } catch (JsonCodecException e) {
      throw new RegistryUnavailableException(
          ecosystem.osvName() + " registry answered with a document that is not understood",
          e
      );
    }
  }

  /** Parses a timestamp of the registry, or returns null when it is not one. */
  protected static Instant instant(final Object value) {
    if (!(value instanceof String text)) {
      return null;
    }
    try {
      return Instant.parse(text);
    } catch (DateTimeParseException e) {
      return null;
    }
  }
}
