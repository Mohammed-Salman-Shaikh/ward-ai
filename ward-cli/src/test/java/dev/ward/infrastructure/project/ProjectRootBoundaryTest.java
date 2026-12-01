package dev.ward.infrastructure.project;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.domain.project.BuildTool;
import dev.ward.domain.project.Language;
import dev.ward.domain.project.Project;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The project root is never above the directory with {@code ward.toml} or the Git top-level. */
class ProjectRootBoundaryTest {
  private static final String WARD_TOML = "ward.toml";
  private static final String POM = "pom.xml";
  private static final String LEAF = "<project><artifactId>leaf</artifactId></project>";

  @TempDir Path outer;

  private Path repo;
  private Path expectedRoot;
  private final FileSystemProjectInspection inspection = new FileSystemProjectInspection();

  @BeforeEach
  void unrelatedParentBuild() throws IOException {
    Files.writeString(outer.resolve("setup.py"), "setup(name=\"unrelated\")\n");
    repo = Files.createDirectories(outer.resolve("repo"));
    expectedRoot = repo.toAbsolutePath().normalize();
  }

  private void write(final Path file, final String content) throws IOException {
    Files.createDirectories(file.getParent());
    Files.writeString(file, content);
  }

  private void write(final String relative, final String content) throws IOException {
    write(repo.resolve(relative), content);
  }

  private void gradleAndPythonSources() throws IOException {
    write("app/settings.gradle.kts", "");
    write("app/build.gradle.kts", "");
    write("app/src/main/java/demo/A.java", "package demo; class A {}\n");
    write("tools/t.py", "x = 1\n");
  }

  @Test
  void directoryWithWardTomlIsTheRootNotTheParentBuild() throws IOException {
    write(WARD_TOML, "");
    gradleAndPythonSources();

    final Project project = inspection.detect(repo).orElseThrow();

    assertThat(project.root()).isEqualTo(expectedRoot);
    assertThat(project.buildTool()).isEqualTo(BuildTool.NONE);
  }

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
  void parentManifestDoesNotDecideAFileInTheDirectoryWithWardToml() throws IOException {
    write(WARD_TOML, "");
    write("tools/t.py", "x = 1\n");

    assertThat(inspection.detect(repo).orElseThrow().root()).isEqualTo(expectedRoot);
  }

  @Test
  void noWardTomlAndNoManifestIsNoProject() throws IOException {
    gradleAndPythonSources();
    Files.delete(outer.resolve("setup.py"));

    assertThat(inspection.detect(repo)).isEmpty();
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
