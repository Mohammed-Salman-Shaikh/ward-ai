package dev.ward.application.gate;

import dev.ward.domain.gate.ProjectFiles;
import java.nio.file.Path;
import java.util.Optional;

/** Every file exists; the two manifests hold the declared dependencies. */
final class ManifestFiles implements ProjectFiles {
  private static final String PACKAGE_JSON =
      "{\n  \"name\": \"app\",\n  \"dependencies\": {\n    \"left-pad\": \"1.3.0\",\n"
          + "    \"left-padd\": \"1.0.0\"\n  }\n}\n";
  private static final String REQUIREMENTS = "# deps\nDjango-Invented_Pkg==1.0\n";

  @Override
  public boolean exists(final Path root, final String path) {
    return true;
  }

  @Override
  public boolean contains(final Path root, final String path, final String text) {
    return true;
  }

  @Override
  public Optional<String> read(final Path root, final String path) {
    return switch (path) {
      case DependencyTrustGateFixture.MANIFEST -> Optional.of(PACKAGE_JSON);
      case DependencyTrustGateFixture.PYTHON_MANIFEST -> Optional.of(REQUIREMENTS);
      default -> Optional.empty();
    };
  }
}
