package dev.ward.application.gate;

import dev.ward.domain.dependency.Ecosystem;
import dev.ward.domain.trust.PackageRegistry;
import dev.ward.domain.trust.RegistryUnavailableException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/** A registry that holds what a test publishes and records the names it is asked about. */
final class FakePackageRegistry implements PackageRegistry {
  private final Ecosystem ecosystem;
  private final Map<String, Map<String, Instant>> packages = new ConcurrentHashMap<>();
  private final List<String> asked = Collections.synchronizedList(new ArrayList<>());
  private final Set<String> undated = ConcurrentHashMap.newKeySet();
  private final Map<String, String> refused = new ConcurrentHashMap<>();
  private final AtomicBoolean down = new AtomicBoolean();

  FakePackageRegistry(final Ecosystem ecosystem) {
    this.ecosystem = ecosystem;
  }

  void publish(final String name, final String version, final String at) {
    packages.computeIfAbsent(name, key -> new ConcurrentHashMap<>()).put(
        version,
        Instant.parse(at)
    );
  }

  /** Makes the registry know {@code version} of {@code name} without a publication date. */
  void publishWithoutDate(final String name, final String version) {
    packages.computeIfAbsent(name, key -> new ConcurrentHashMap<>());
    undated.add(name + "@" + version);
  }

  /** Makes the registry unable to answer for {@code name}, for {@code reason}. */
  void refuse(final String name, final String reason) {
    refused.put(name, reason);
  }

  /** Makes every later question fail as if the registry could not be reached. */
  void goDown() {
    down.set(true);
  }

  List<String> asked() {
    return List.copyOf(asked);
  }

  @Override
  public Ecosystem ecosystem() {
    return ecosystem;
  }

  @Override
  public Optional<String> unsupported(final String name) {
    return Optional.ofNullable(refused.get(name));
  }

  @Override
  public boolean exists(final String name) {
    ask(name);
    return packages.containsKey(name);
  }

  @Override
  public Optional<Instant> publishedAt(final String name, final String version) {
    ask(name);
    return Optional.ofNullable(packages.getOrDefault(name, Map.of()).get(version));
  }

  private void ask(final String name) {
    if (down.get()) {
      throw new RegistryUnavailableException("the registry cannot be reached");
    }
    asked.add(name);
  }
}
