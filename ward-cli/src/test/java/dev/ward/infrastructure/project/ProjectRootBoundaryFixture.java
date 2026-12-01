package dev.ward.infrastructure.project;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

/** The repository, its unrelated parent build and the file helpers of the root-boundary tests. */
abstract class ProjectRootBoundaryFixture {
  static final String WARD_TOML = "ward.toml";
  static final String POM = "pom.xml";
  static final String LEAF = "<project><artifactId>leaf</artifactId></project>";

  @TempDir Path outer;

  Path repo;
  Path expectedRoot;
  final FileSystemProjectInspection inspection = new FileSystemProjectInspection();

  @BeforeEach
  void unrelatedParentBuild() throws IOException {
    Files.writeString(outer.resolve("setup.py"), "setup(name=\"unrelated\")\n");
    repo = Files.createDirectories(outer.resolve("repo"));
    expectedRoot = repo.toAbsolutePath().normalize();
  }

  void write(final Path file, final String content) throws IOException {
    Files.createDirectories(file.getParent());
    Files.writeString(file, content);
  }

  void write(final String relative, final String content) throws IOException {
    write(repo.resolve(relative), content);
  }

  void gradleAndPythonSources() throws IOException {
    write("app/settings.gradle.kts", "");
    write("app/build.gradle.kts", "");
    write("app/src/main/java/demo/A.java", "package demo; class A {}\n");
    write("tools/t.py", "x = 1\n");
  }
}
