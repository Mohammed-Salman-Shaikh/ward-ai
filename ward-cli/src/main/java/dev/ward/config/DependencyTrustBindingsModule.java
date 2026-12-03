package dev.ward.config;

import dagger.Module;
import dagger.Provides;
import dagger.multibindings.ElementsIntoSet;
import dev.ward.domain.json.JsonCodec;
import dev.ward.domain.trust.PackageRegistry;
import dev.ward.infrastructure.trust.RegistryHttp;
import dev.ward.infrastructure.trust.cargo.CratesRegistry;
import dev.ward.infrastructure.trust.dotnet.NugetRegistry;
import dev.ward.infrastructure.trust.maven.MavenCentralRegistry;
import dev.ward.infrastructure.trust.node.NpmRegistry;
import dev.ward.infrastructure.trust.python.PypiRegistry;
import dev.ward.infrastructure.trust.swift.SwiftUrlRegistry;
import java.util.Optional;
import java.util.Set;
import javax.inject.Named;

/**
 * Binds the registries the {@code dependency-trust} gate asks, one per ecosystem of the dependency
 * inventory: Maven Central (Maven and Gradle), npm, PyPI, GitHub tags (SwiftPM), crates.io and
 * NuGet. {@code DependencyTrustBindingsModuleTest} fails when an ecosystem has none.
 */
@Module
interface DependencyTrustBindingsModule {
  @Provides
  static RegistryHttp registryHttp(@Named("ward.version") final String wardVersion) {
    return new RegistryHttp(wardVersion);
  }

  @Provides
  @ElementsIntoSet
  static Set<PackageRegistry> registries(final RegistryHttp http, final JsonCodec codec) {
    return Set.of(
        new MavenCentralRegistry(MavenCentralRegistry.PUBLIC_REPOSITORY, http),
        new NpmRegistry(NpmRegistry.PUBLIC, http, codec),
        new PypiRegistry(PypiRegistry.PUBLIC, http, codec),
        new SwiftUrlRegistry(
            SwiftUrlRegistry.PUBLIC,
            Optional.ofNullable(System.getenv("GITHUB_TOKEN")).filter(token -> !token.isBlank()),
            http,
            codec
        ),
        new CratesRegistry(CratesRegistry.PUBLIC, http, codec),
        new NugetRegistry(NugetRegistry.PUBLIC_FLAT, NugetRegistry.PUBLIC_REGISTRATION, http, codec)
    );
  }
}
