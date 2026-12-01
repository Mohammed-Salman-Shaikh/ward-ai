package dev.ward.application.dependency;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.domain.project.BuildTool;
import dev.ward.domain.project.Framework;
import dev.ward.domain.project.Language;
import dev.ward.domain.project.Project;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** A sources-only root has an empty inventory instead of failing the gates that read it. */
class SourcesOnlyInventoryTest {
  @Test
  void aSourcesOnlyRootResolvesToNoPackages() {
    final Project root =
        new Project(Path.of("/repo"), Language.JAVA, BuildTool.NONE, Framework.NONE);

    assertThat(new DependencyInventoryService(Map.of()).inventory(root).entryCount()).isZero();
  }
}
