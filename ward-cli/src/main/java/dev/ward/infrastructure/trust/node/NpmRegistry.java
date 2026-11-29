package dev.ward.infrastructure.trust.node;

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

/** The npm registry: {@code <base>/<name>}, whose {@code time} object dates every version. */
public final class NpmRegistry extends HttpPackageRegistry {
  /** The public npm registry. */
  public static final String PUBLIC = "https://registry.npmjs.org";

  private final String base;

  /** Creates the reader of the registry at {@code base}. */
  public NpmRegistry(final String base, final RegistryHttp http, final JsonCodec codec) {
    super(Ecosystem.NPM, http, codec);
    this.base = base;
  }

  @Override
  protected URI uri(final String name) {
    final String encoded = URLEncoder.encode(name, StandardCharsets.UTF_8).replace("%40", "@");
    return URI.create(base + "/" + encoded);
  }

  @Override
  protected Map<String, Instant> published(final Map<?, ?> document) {
    final Map<String, Instant> times = new HashMap<>();
    if (document.get("time") instanceof Map<?, ?> time) {
      time.forEach(
          (version, value) -> {
            final Instant instant = instant(value);
            if (version instanceof String key && instant != null) {
              times.put(key, instant);
            }
          }
      );
    }
    return times;
  }
}
