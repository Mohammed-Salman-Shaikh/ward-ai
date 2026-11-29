package dev.ward.config;

import dagger.Module;
import dagger.Provides;
import dagger.multibindings.IntoSet;
import dev.ward.domain.json.JsonCodec;
import dev.ward.domain.trust.PackageRegistry;
import dev.ward.infrastructure.trust.RegistryHttp;
import dev.ward.infrastructure.trust.node.NpmRegistry;
import dev.ward.infrastructure.trust.python.PypiRegistry;
import javax.inject.Named;

/** Binds the registries the {@code dependency-trust} gate asks: npm and PyPI. */
@Module
interface DependencyTrustBindingsModule {
  @Provides
  static RegistryHttp registryHttp(@Named("ward.version") final String wardVersion) {
    return new RegistryHttp(wardVersion);
  }

  @Provides
  @IntoSet
  static PackageRegistry npmRegistry(final RegistryHttp http, final JsonCodec codec) {
    return new NpmRegistry(NpmRegistry.PUBLIC, http, codec);
  }

  @Provides
  @IntoSet
  static PackageRegistry pypiRegistry(final RegistryHttp http, final JsonCodec codec) {
    return new PypiRegistry(PypiRegistry.PUBLIC, http, codec);
  }
}
