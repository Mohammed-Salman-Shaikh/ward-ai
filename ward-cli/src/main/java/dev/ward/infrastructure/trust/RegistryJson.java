package dev.ward.infrastructure.trust;

import dev.ward.domain.json.JsonCodec;
import dev.ward.domain.json.JsonCodecException;
import dev.ward.domain.trust.RegistryUnavailableException;
import java.net.URI;
import java.util.Map;
import java.util.Optional;

/** Reads a registry document as a JSON object; the adapters that ask several documents use it. */
public final class RegistryJson {
  private final RegistryHttp http;
  private final JsonCodec codec;
  private final String registry;

  /** Creates the reader; {@code registry} names the registry in error messages. */
  public RegistryJson(final RegistryHttp http, final JsonCodec codec, final String registry) {
    this.http = http;
    this.codec = codec;
    this.registry = registry;
  }

  /**
   * Returns the JSON object at {@code uri}, or empty when the registry answers 404.
   *
   * @throws RegistryUnavailableException if the registry cannot be asked or its answer is not a
   *     JSON object
   */
  public Optional<Map<?, ?>> get(final URI uri, final Map<String, String> headers) {
    return http.get(uri, headers).map(this::parse);
  }

  /** Returns whether the registry holds a document at {@code uri}. */
  public boolean exists(final URI uri) {
    return http.get(uri).isPresent();
  }

  private Map<?, ?> parse(final String body) {
    try {
      return codec.fromJson(body, Map.class);
    } catch (JsonCodecException e) {
      throw new RegistryUnavailableException(
          registry + " registry answered with a document that is not understood",
          e
      );
    }
  }
}
