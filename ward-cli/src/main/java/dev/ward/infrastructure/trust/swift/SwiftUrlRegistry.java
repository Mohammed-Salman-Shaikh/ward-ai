package dev.ward.infrastructure.trust.swift;

import dev.ward.domain.dependency.Ecosystem;
import dev.ward.domain.json.JsonCodec;
import dev.ward.domain.trust.PackageRegistry;
import dev.ward.infrastructure.trust.RegistryHttp;
import dev.ward.infrastructure.trust.RegistryJson;
import dev.ward.infrastructure.trust.RegistryTimes;
import java.net.URI;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * SwiftPM packages are Git repositories, so the source is the registry: a repository on github.com
 * exists when the GitHub API knows it, and a version was published when its tag was made. An
 * annotated tag is dated by its tagger and a lightweight tag by the commit it points at; the tag is
 * the version or the version with a {@code v} prefix. Other hosts serve no tag date that Ward
 * reads, so their packages are not checked. A token, when one is given, is sent only to this API.
 */
public final class SwiftUrlRegistry implements PackageRegistry {
  /** The public GitHub API. */
  public static final String PUBLIC = "https://api.github.com";

  private static final String HOST = "github.com/";
  private static final int PATH_SEGMENTS = 2;
  private final String base;
  private final Map<String, String> headers;
  private final RegistryJson json;
  private final Map<String, Boolean> known = new ConcurrentHashMap<>();
  private final Map<String, Optional<Instant>> dates = new ConcurrentHashMap<>();

  /** Creates the reader of the API at {@code base}; {@code token} authenticates when present. */
  public SwiftUrlRegistry(
      final String base,
      final Optional<String> token,
      final RegistryHttp http,
      final JsonCodec codec
  ) {
    this.base = base;
    this.headers = token.map(value -> Map.of("Authorization", "Bearer " + value)).orElse(Map.of());
    this.json = new RegistryJson(http, codec, "GitHub");
  }

  @Override
  public Ecosystem ecosystem() {
    return Ecosystem.SWIFT_URL;
  }

  @Override
  public Optional<String> unsupported(final String name) {
    final boolean github =
        name.startsWith(HOST) && name.substring(HOST.length()).split("/").length == PATH_SEGMENTS;
    return github
        ? Optional.empty()
        : Optional.of("only repositories on github.com serve a tag date that Ward reads");
  }

  @Override
  public boolean exists(final String name) {
    return known.computeIfAbsent(
        name,
        repository -> json.get(URI.create(base + "/repos/" + path(repository)), headers).isPresent()
    );
  }

  @Override
  public Optional<Instant> publishedAt(final String name, final String version) {
    return dates.computeIfAbsent(name + "@" + version, key -> date(name, version));
  }

  private Optional<Instant> date(final String name, final String version) {
    final String repository = base + "/repos/" + path(name);
    return tag(repository, version).or(() -> tag(repository, "v" + version));
  }

  private Optional<Instant> tag(final String repository, final String tag) {
    return json.get(URI.create(repository + "/git/ref/tags/" + tag), headers)
        .flatMap(
            ref -> ref.get("object") instanceof Map<?,
            ?> object ? Optional.of(object) : Optional.empty()
        )
        .flatMap(object -> dated(repository, object));
  }

  private Optional<Instant> dated(final String repository, final Map<?, ?> object) {
    final boolean annotated = "tag".equals(object.get("type"));
    final String route = annotated ? "/git/tags/" : "/git/commits/";
    return json.get(URI.create(repository + route + object.get("sha")), headers)
        .flatMap(
            document ->
                document.get(annotated ? "tagger" : "committer") instanceof Map<?,
            ?> who
                ? RegistryTimes.parse(who.get("date"))
                : Optional.empty()
        );
  }

  private static String path(final String name) {
    return name.substring(HOST.length());
  }
}
