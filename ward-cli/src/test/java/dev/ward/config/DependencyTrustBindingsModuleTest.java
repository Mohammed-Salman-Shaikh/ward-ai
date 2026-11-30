package dev.ward.config;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.domain.dependency.Ecosystem;
import dev.ward.domain.trust.PackageRegistry;
import dev.ward.infrastructure.json.ForyJsonCodec;
import dev.ward.infrastructure.trust.RegistryHttp;
import java.util.Arrays;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Every ecosystem of the dependency inventory has a registry adapter (#933). */
class DependencyTrustBindingsModuleTest {
  @Test
  void everyEcosystemMapsToExactlyOneRegistryAdapter() {
    final Set<PackageRegistry> registries =
        DependencyTrustBindingsModule.registries(new RegistryHttp("test"), new ForyJsonCodec());
    assertThat(registries.stream().map(PackageRegistry::ecosystem))
        .containsExactlyInAnyOrderElementsOf(Arrays.asList(Ecosystem.values()));
  }
}
