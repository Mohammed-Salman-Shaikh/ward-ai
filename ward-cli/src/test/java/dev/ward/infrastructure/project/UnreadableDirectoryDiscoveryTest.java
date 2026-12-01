package dev.ward.infrastructure.project;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import dev.ward.domain.project.DiscoveredProject;
import dev.ward.infrastructure.project.jvm.JvmSourceLanguages;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Discovery skips a directory it cannot read and goes on with the other projects. */
class UnreadableDirectoryDiscoveryTest {
  private static final String POM = "pom.xml";
  private static final String LEAF = "<project><artifactId>leaf</artifactId></project>";
  private static final String OPEN = "rwxr-xr-x";

  @TempDir Path root;

  private final List<Path> restricted = new ArrayList<>();
  private final FileSystemProjectInspection inspection = new FileSystemProjectInspection();

  @AfterEach
  void restore() throws IOException {
    for (final Path dir : restricted) {
      Files.setPosixFilePermissions(dir, PosixFilePermissions.fromString(OPEN));
    }
  }

  private void restrict(final Path dir, final String permissions) throws IOException {
    Files.setPosixFilePermissions(dir, PosixFilePermissions.fromString(permissions));
    restricted.add(dir);
    assumeFalse(Files.isReadable(dir), "the OS user reads anything");
  }

  private void lockedDirectory(final String relative) throws IOException {
    restrict(Files.createDirectories(root.resolve(relative)), "---------");
  }

  private void apiProject() throws IOException {
    Files.createDirectories(root.resolve(".git"));
    Files.writeString(Files.createDirectories(root.resolve("api")).resolve(POM), LEAF);
  }

  @Test
  void unreadableDirectoryAtTheDepthLimitIsSkipped() throws IOException {
    apiProject();
    Files.createDirectories(root.resolve("a/b/c"));
    lockedDirectory("a/b/c/d");

    final List<DiscoveredProject> found = inspection.discover(root);

    assertThat(found)
        .extracting(project -> project.project().root().getFileName().toString())
        .containsExactly("api");
  }

  @Test
  void unreadableDirectoryBelowTheDepthLimitIsSkipped() throws IOException {
    apiProject();
    lockedDirectory("a/b");

    assertThat(inspection.discover(root)).hasSize(1);
  }

  @Test
  void unreadableDirectoryAboveTheStartIsNoProject() throws IOException {
    final Path start = Files.createDirectories(root.resolve("a/b"));
    restrict(root.resolve("a"), "--x------");

    assertThat(inspection.detect(start)).isEmpty();
  }

  @Test
  void unreadableDirectoryDoesNotStopJvmLanguageDetection() throws IOException {
    Files.writeString(root.resolve(POM), LEAF);
    Files.createDirectories(root.resolve("src/main/java"));
    lockedDirectory("docs/private");

    assertThat(JvmSourceLanguages.of(root)).isNotEmpty();
  }
}
