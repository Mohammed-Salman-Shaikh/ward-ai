package dev.ward.infrastructure.rule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.ward.analysis.domain.rule.ProjectFiles;
import dev.ward.domain.FakeCommandExecutor;
import dev.ward.domain.process.CommandResult;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;
import dev.ward.domain.config.WardException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The manifest reader: Git-ignored manifests are dropped, and a Git failure drops none. */
class FileSystemManifestsTest {
  private static final String MANIFEST = "package.json";
  private static final Set<String> NAMES = Set.of(MANIFEST);

  @TempDir Path root;

  @Test
  void dropsManifestsThatGitIgnores() throws IOException {
    write(MANIFEST);
    write("examples/old/package.json");
    final FakeCommandExecutor git =
        new FakeCommandExecutor(
            new CommandResult(
                0,
                "examples/old/package.json\u0000",
                "",
                FakeCommandExecutor.DURATION,
                null
            )
        );

    assertThat(FileSystemManifests.read(root, NAMES, git).paths()).containsExactly(MANIFEST);
    assertThat(git.commands.get(0))
        .containsExactly("git", "ls-files", "-o", "-i", "--exclude-standard", "--directory", "-z");
  }

  @Test
  void dropsManifestsInAnIgnoredDirectory() throws IOException {
    write(MANIFEST);
    write("examples/old/package.json");
    final FakeCommandExecutor git =
        new FakeCommandExecutor(
            new CommandResult(0, "examples/old/\u0000", "", FakeCommandExecutor.DURATION, null)
        );

    assertThat(FileSystemManifests.read(root, NAMES, git).paths()).containsExactly(MANIFEST);
  }

  @Test
  void keepsEveryManifestWhenGitFails() throws IOException {
    write(MANIFEST);
    final FakeCommandExecutor git = new FakeCommandExecutor(128, "", "not a git repository");

    assertThat(FileSystemManifests.read(root, NAMES, git).paths()).containsExactly(MANIFEST);
  }

  @Test
  void knowsEveryExistingFileButReadsOnlyTheWantedOnes() throws IOException {
    write(MANIFEST);
    write("src/styles.css");
    write("coverage/package.json");
    final FakeCommandExecutor git =
        new FakeCommandExecutor(
            new CommandResult(0, "coverage/\u0000", "", FakeCommandExecutor.DURATION, null)
        );

    final ProjectFiles files = FileSystemManifests.read(root, NAMES, git);

    assertThat(files.paths()).containsExactly(MANIFEST);
    assertThat(files.contains("src/styles.css")).isTrue();
    assertThat(files.existingPaths()).contains("src/styles.css", "coverage/package.json", MANIFEST);
  }

  @Test
  void skipsAGlobMatchThatIsNotTextAndWarnsWithItsPath() throws IOException {
    write(MANIFEST);
    final Path binary = root.resolve("tests/file_png.txt");
    Files.createDirectories(binary.getParent());
    Files.write(binary, new byte[] {(byte)0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, (byte)0xFF});
    final List<String> warnings = new ArrayList<>();
    final Logger logger = Logger.getLogger(FileSystemManifests.class.getName());
    final Handler handler = new Capture(warnings);
    logger.addHandler(handler);
    try {
      final ProjectFiles files =
          FileSystemManifests.read(
              root,
              Set.of(MANIFEST, "*.txt"),
              new FakeCommandExecutor(128, "", "not a git repository")
          );

      assertThat(files.paths()).containsExactly(MANIFEST);
    } finally {
      logger.removeHandler(handler);
    }
    assertThat(warnings).hasSize(1);
    assertThat(warnings.get(0)).contains("tests/file_png.txt").doesNotContain(root.toString());
  }

  @Test
  void namesAnExactManifestThatIsNotValidText() throws IOException {
    Files.write(root.resolve(MANIFEST), new byte[] {'{', (byte)0xFF, (byte)0xFE, '}'});

    assertThatThrownBy(
        () ->
            FileSystemManifests.read(
                root,
                NAMES,
                new FakeCommandExecutor(128, "", "not a git repository")
            )
    )
        .isInstanceOf(WardException.class)
        .hasMessageContaining(MANIFEST)
        .hasMessageContaining("UTF-8");
  }

  private void write(final String path) throws IOException {
    final Path file = root.resolve(path);
    Files.createDirectories(file.getParent());
    Files.writeString(file, "{}");
  }

  /** Collects the messages of the warnings it receives. */
  private static final class Capture extends Handler {
    private final List<String> messages;

    Capture(final List<String> messages) {
      super();
      this.messages = messages;
    }

    @Override
    public void publish(final LogRecord record) {
      if (record.getLevel().intValue() >= Level.WARNING.intValue()) {
        messages.add(new SimpleFormatter().formatMessage(record));
      }
    }

    @Override
    public void flush() {
      // nothing is buffered
    }

    @Override
    public void close() {
      // nothing is held
    }
  }
}
