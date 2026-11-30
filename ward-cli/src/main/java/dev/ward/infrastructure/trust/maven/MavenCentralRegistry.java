package dev.ward.infrastructure.trust.maven;

import dev.ward.domain.dependency.Ecosystem;
import dev.ward.domain.trust.PackageRegistry;
import dev.ward.infrastructure.trust.RegistryHttp;
import java.net.URI;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Maven Central, for Maven and Gradle projects, read from its repository layout: an artifact
 * exists when its {@code maven-metadata.xml} is there, and a version was published when its POM was
 * uploaded, which is the {@code Last-Modified} time of the file (the time the search API of Central
 * gives the version). Packages that only a private repository holds are not known here: list them
 * as internal.
 */
public final class MavenCentralRegistry implements PackageRegistry {
  /** The repository of Maven Central. */
  public static final String PUBLIC_REPOSITORY = "https://repo1.maven.org/maven2";

  private final String repository;
  private final RegistryHttp http;
  private final Map<String, Boolean> known = new ConcurrentHashMap<>();
  private final Map<String, Optional<Instant>> dates = new ConcurrentHashMap<>();

  /** Creates the reader of the repository at {@code repository}. */
  public MavenCentralRegistry(final String repository, final RegistryHttp http) {
    this.repository = repository;
    this.http = http;
  }

  @Override
  public Ecosystem ecosystem() {
    return Ecosystem.MAVEN;
  }

  @Override
  public Optional<String> unsupported(final String name) {
    return name.indexOf(':') > 0
        ? Optional.empty()
        : Optional.of("it is not a group:artifact name");
  }

  @Override
  public boolean exists(final String name) {
    return known.computeIfAbsent(
        name,
        key -> http.get(URI.create(directory(key) + "/maven-metadata.xml")).isPresent()
    );
  }

  @Override
  public Optional<Instant> publishedAt(final String name, final String version) {
    return dates.computeIfAbsent(
        name + "@" + version,
        key -> {
          final String artifact = name.substring(name.indexOf(':') + 1);
          return http.lastModified(
              URI.create(directory(name) + "/" + version + "/" + artifact + "-" + version + ".pom")
          );
        }
    );
  }

  private String directory(final String name) {
    final int colon = name.indexOf(':');
    return repository + "/" + name.substring(0, colon).replace('.', '/') + "/"
        + name.substring(colon + 1);
  }
}
