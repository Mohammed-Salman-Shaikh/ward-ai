package dev.ward.infrastructure.project;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.domain.project.BuildTool;
import dev.ward.domain.project.Project;
import java.io.IOException;
import org.junit.jupiter.api.Test;

/** The project root is never above the directory with {@code ward.toml}. */
class ProjectRootBoundaryTest extends ProjectRootBoundaryFixture {
  @Test
  void directoryWithWardTomlIsTheRootNotTheParentBuild() throws IOException {
    write(WARD_TOML, "");
    gradleAndPythonSources();

    final Project project = inspection.detect(repo).orElseThrow();

    assertThat(project.root()).isEqualTo(expectedRoot);
    assertThat(project.buildTool()).isEqualTo(BuildTool.NONE);
  }

  @Test
  void parentManifestDoesNotDecideAFileInTheDirectoryWithWardToml() throws IOException {
    write(WARD_TOML, "");
    write("tools/t.py", "x = 1\n");

    assertThat(inspection.detect(repo).orElseThrow().root()).isEqualTo(expectedRoot);
  }

  @Test
  void rootManifestBesideWardTomlStillDecidesTheProject() throws IOException {
    write(WARD_TOML, "");
    write(POM, LEAF);

    final Project project = inspection.detect(repo).orElseThrow();

    assertThat(project.buildTool()).isEqualTo(BuildTool.MAVEN);
    assertThat(project.root()).isEqualTo(expectedRoot);
  }

  @Test
  void aggregatorSearchStopsAtTheDirectoryWithWardToml() throws IOException {
    write(outer.resolve(POM), "<project><modules><module>repo</module></modules></project>");
    write(WARD_TOML, "");
    write(POM, LEAF);

    assertThat(inspection.detect(repo).orElseThrow().root()).isEqualTo(expectedRoot);
  }
}
