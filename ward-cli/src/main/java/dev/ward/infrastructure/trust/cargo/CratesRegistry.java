package dev.ward.infrastructure.trust.cargo;

import dev.ward.domain.dependency.Ecosystem;
import dev.ward.domain.json.JsonCodec;
import dev.ward.infrastructure.trust.HttpPackageRegistry;
import dev.ward.infrastructure.trust.RegistryHttp;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * crates.io: {@code <base>/api/v1/crates/<name>}, whose {@code versions} list gives each version's
 * {@code created_at}.
 */
public final class CratesRegistry extends HttpPackageRegistry {
  /** The public crates.io. */
  public static final String PUBLIC = "https://crates.io";

  private final String base;

  /** Creates the reader of the registry at {@code base}. */
  public CratesRegistry(final String base, final RegistryHttp http, final JsonCodec codec) {
    super(Ecosystem.CRATES_IO, http, codec);
    this.base = base;
  }

  @Override
  protected URI uri(final String name) {
    return URI.create(base + "/api/v1/crates/" + URLEncoder.encode(name, StandardCharsets.UTF_8));
  }

  @Override
  protected Map<String, Instant> published(final Map<?, ?> document) {
    final Map<String, Instant> times = new HashMap<>();
    if (document.get("versions") instanceof Iterable<?> versions) {
      for (final Object version : versions) {
        addPublished(version, times);
      }
    }
    return times;
  }

  private void addPublished(final Object version, final Map<String, Instant> times) {
    if (version instanceof Map<?, ?> entry && entry.get("num") instanceof String number) {
      final Instant created = instant(entry.get("created_at"));
      if (created != null) {
        times.put(number, created);
      }
    }
  }
}
