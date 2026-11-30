package dev.ward.infrastructure.trust.dotnet;

import dev.ward.domain.dependency.Ecosystem;
import dev.ward.domain.json.JsonCodec;
import dev.ward.domain.trust.PackageRegistry;
import dev.ward.infrastructure.trust.RegistryHttp;
import dev.ward.infrastructure.trust.RegistryJson;
import dev.ward.infrastructure.trust.RegistryTimes;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * nuget.org through the v3 API: an id exists when the flat container lists it, and a version is
 * dated by the {@code published} field of its registration leaf. Ids and versions are lower case
 * in the addresses, and a version loses its build metadata.
 */
public final class NugetRegistry implements PackageRegistry {
  /** The flat container of nuget.org. */
  public static final String PUBLIC_FLAT = "https://api.nuget.org/v3-flatcontainer";

  /** The registration hive of nuget.org that includes SemVer 2.0.0 packages. */
  public static final String PUBLIC_REGISTRATION = "https://api.nuget.org/v3/registration5-gz-semver2";

  private final String flat;
  private final String registration;
  private final RegistryJson json;
  private final Map<String, Boolean> known = new ConcurrentHashMap<>();
  private final Map<String, Optional<Instant>> dates = new ConcurrentHashMap<>();
  private final RegistryHttp http;

  /** Creates the reader of the flat container at {@code flat} and the hive at {@code registration}. */
  public NugetRegistry(
      final String flat,
      final String registration,
      final RegistryHttp http,
      final JsonCodec codec
  ) {
    this.flat = flat;
    this.registration = registration;
    this.http = http;
    this.json = new RegistryJson(http, codec, "NuGet");
  }

  @Override
  public Ecosystem ecosystem() {
    return Ecosystem.NUGET;
  }

  @Override
  public boolean exists(final String name) {
    return known.computeIfAbsent(
        name,
        id -> http.get(URI.create(flat + "/" + segment(id) + "/index.json")).isPresent()
    );
  }

  @Override
  public Optional<Instant> publishedAt(final String name, final String version) {
    return dates.computeIfAbsent(name + "@" + version, key -> date(name, version));
  }

  private Optional<Instant> date(final String name, final String version) {
    final String plain = version.contains("+") ? version.substring(
        0,
        version.indexOf('+')
    ) : version;
    final URI uri = URI.create(registration + "/" + segment(name) + "/" + segment(plain) + ".json");
    return json.get(uri, Map.of()).flatMap(leaf -> RegistryTimes.parse(leaf.get("published")));
  }

  private static String segment(final String text) {
    return URLEncoder.encode(text.toLowerCase(Locale.ROOT), StandardCharsets.UTF_8);
  }
}
