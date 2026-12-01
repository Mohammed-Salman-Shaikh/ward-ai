package dev.ward.infrastructure.project;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.domain.project.Language;
import dev.ward.domain.project.Project;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** The project root is never above the Git top-level, and sources-only projects. */
class ProjectRootGitBoundaryTest extends ProjectRootBoundaryFixture {
  @Test
  void sourcesOnlyProjectTakesTheLanguagesOfItsNestedProjects() throws IOException {
    write(WARD_TOML, "");
    gradleAndPythonSources();
    write("tools/pyproject.toml", "[project]\nname = \"tools\"\nversion = \"0\"\n");

    final Project project = inspection.detect(repo).orElseThrow();

    assertThat(project.languages()).contains(Language.JAVA, Language.PYTHON);
  }

  @Test
  void gitTopLevelStopsTheSearchWithoutWardToml() throws IOException {
    Files.createDirectories(repo.resolve(".git"));
    gradleAndPythonSources();
    final Path sub = Files.createDirectories(repo.resolve("docs/guide"));

    assertThat(inspection.detect(sub)).isEmpty();
    assertThat(inspection.detect(repo)).isEmpty();
  }

  @Test
  void wardTomlAboveTheStartIsFoundWithinTheGitTopLevel() throws IOException {
    Files.createDirectories(repo.resolve(".git"));
    write(WARD_TOML, "");
    gradleAndPythonSources();
    final Path sub = Files.createDirectories(repo.resolve("docs/guide"));

    final Project project = inspection.detect(sub).orElseThrow();

    assertThat(project.root()).isEqualTo(expectedRoot);
    assertThat(project.repositoryRoot()).isEqualTo(expectedRoot);
  }

  @Test
  void noWardTomlAndNoManifestIsNoProject() throws IOException {
    gradleAndPythonSources();
    Files.delete(outer.resolve("setup.py"));

    assertThat(inspection.detect(repo)).isEmpty();
  }
}
