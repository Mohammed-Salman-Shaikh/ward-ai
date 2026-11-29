package dev.ward.infrastructure.trust;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.infrastructure.json.ForyJsonCodec;
import dev.ward.infrastructure.trust.node.NpmRegistry;
import dev.ward.infrastructure.trust.python.PypiRegistry;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * Asks the real npm registry and PyPI about long-published packages and about a name that no one
 * holds. Skipped unless {@code -Dward.dependency.trust.network=true}; needs the network.
 */
@EnabledIfSystemProperty(named = "ward.dependency.trust.network", matches = "true")
class DependencyTrustNetworkSmokeTest {
  private static final String INVENTED = "ward-no-such-package-0f3a9c1e7b";

  private final RegistryHttp http = new RegistryHttp("smoke");

  @Test
  void npmKnowsLeftPadAndDatesItAndDoesNotKnowAnInventedName() {
    final NpmRegistry registry = new NpmRegistry(NpmRegistry.PUBLIC, http, new ForyJsonCodec());
    assertThat(registry.exists("left-pad")).isTrue();
    assertThat(registry.exists("@types/node")).isTrue();
    assertThat(registry.publishedAt("left-pad", "1.3.0")).isPresent();
    assertThat(registry.publishedAt("left-pad", "1.3.0").orElseThrow())
        .isBefore(Instant.parse("2020-01-01T00:00:00Z"));
    assertThat(registry.exists(INVENTED)).isFalse();
  }

  @Test
  void pypiKnowsRequestsAndDatesItAndDoesNotKnowAnInventedName() {
    final PypiRegistry registry = new PypiRegistry(PypiRegistry.PUBLIC, http, new ForyJsonCodec());
    assertThat(registry.exists("requests")).isTrue();
    assertThat(registry.publishedAt("requests", "2.31.0")).isPresent();
    assertThat(registry.exists(INVENTED)).isFalse();
  }
}
