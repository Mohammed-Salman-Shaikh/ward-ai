package dev.ward.infrastructure.trust.python;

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
import java.util.Optional;

/**
 * PyPI: {@code <base>/pypi/<name>/json}, whose {@code releases} object lists the files of every
 * version; a version was published when its first file was uploaded.
 */
public final class PypiRegistry extends HttpPackageRegistry {
  /** The public PyPI. */
  public static final String PUBLIC = "https://pypi.org";

  private final String base;

  /** Creates the reader of the index at {@code base}. */
  public PypiRegistry(final String base, final RegistryHttp http, final JsonCodec codec) {
    super(Ecosystem.PYPI, http, codec);
    this.base = base;
  }

  @Override
  protected URI uri(final String name) {
    return URI.create(base + "/pypi/" + URLEncoder.encode(name, StandardCharsets.UTF_8) + "/json");
  }

  @Override
  protected Map<String, Instant> published(final Map<?, ?> document) {
    final Map<String, Instant> times = new HashMap<>();
    if (document.get("releases") instanceof Map<?, ?> releases) {
      releases.forEach(
          (version, files) -> {
            if (version instanceof String key && files instanceof Iterable<?> list) {
              firstUpload(list).ifPresent(instant -> times.put(key, instant));
            }
          }
      );
    }
    return times;
  }

  private static Optional<Instant> firstUpload(final Iterable<?> files) {
    Instant first = null;
    for (final Object file : files) {
      if (file instanceof Map<?, ?> entry) {
        final Instant uploaded = instant(entry.get("upload_time_iso_8601"));
        if (uploaded != null && (first == null || uploaded.isBefore(first))) {
          first = uploaded;
        }
      }
    }
    return Optional.ofNullable(first);
  }
}
