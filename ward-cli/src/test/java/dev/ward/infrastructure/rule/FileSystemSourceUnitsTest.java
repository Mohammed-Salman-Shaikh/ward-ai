package dev.ward.infrastructure.rule;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.domain.FakeCommandExecutor;
import dev.ward.domain.process.CommandExecutor;
import dev.ward.domain.process.CommandResult;
import dev.ward.infrastructure.process.ProcessCommandExecutor;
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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FileSystemSourceUnitsTest {
  private static final String SOURCE = "class A {}\n";
  private static final String APP_JS = "src/App.js";

  @TempDir Path root;

  @Test
  void skipsJvmFilesUnderAMavenOrGradleResourceFolder() throws IOException {
    write("src/main/java/A.java");
    write("module/src/test/java/B.java");
    write("module/src/test/resources/fixtures/Broken.java");
    write("src/main/resources/C.kt");

    assertThat(paths(Set.of(AnalysisLanguage.JAVA, AnalysisLanguage.KOTLIN)))
        .containsExactly("module/src/test/java/B.java", "src/main/java/A.java");
  }

  @Test
  void skipsASourceThatIsNotValidTextAndWarnsWithItsPath() throws IOException {
    write(APP_JS);
    Files.write(
        root.resolve("src/Broken.js"),
        new byte[] {(byte)0x89, 'P', 'N', 'G', (byte)0xFF, (byte)0xFE}
    );
    final List<String> warnings = new ArrayList<>();
    final Logger logger = Logger.getLogger(FileSystemSourceUnits.class.getName());
    final Handler handler = new Capture(warnings);
    logger.addHandler(handler);
    try {
      assertThat(paths(Set.of(AnalysisLanguage.JAVASCRIPT))).containsExactly(APP_JS);
    } finally {
      logger.removeHandler(handler);
    }
    assertThat(warnings).hasSize(1);
    assertThat(warnings.get(0)).contains("src/Broken.js").doesNotContain(root.toString());
  }

  @Test
  void skipsMinifiedScripts() throws IOException {
    write(APP_JS);
    write("assets/private/dat.gui.min.js");
    write("assets/lib.min.mjs");

    assertThat(paths(Set.of(AnalysisLanguage.JAVASCRIPT))).containsExactly(APP_JS);
  }

  @Test
  void keepsOtherLanguagesInAResourcesFolder() throws IOException {
    write("src/pkg/resources/tool.py");

    assertThat(paths(Set.of(AnalysisLanguage.PYTHON))).containsExactly("src/pkg/resources/tool.py");
  }

  @Test
  void skipsSourcesThatGitIgnores() throws IOException {
    write(APP_JS);
    write("coverage/lcov-report/index.js");
    final FakeCommandExecutor git =
        new FakeCommandExecutor(
            new CommandResult(
                0,
                "coverage/lcov-report/index.js\u0000",
                "",
                FakeCommandExecutor.DURATION,
                null
            )
        );

    assertThat(paths(git, Set.of(AnalysisLanguage.JAVASCRIPT))).containsExactly(APP_JS);
  }

  @Test
  void skipsSourcesInAnIgnoredDirectory() throws IOException {
    write(APP_JS);
    write("coverage/lcov-report/index.js");
    final FakeCommandExecutor git =
        new FakeCommandExecutor(
            new CommandResult(0, "coverage/\u0000", "", FakeCommandExecutor.DURATION, null)
        );

    assertThat(paths(git, Set.of(AnalysisLanguage.JAVASCRIPT))).containsExactly(APP_JS);
  }

  @Test
  void keepsEverySourceWhenGitFails() throws IOException {
    write(APP_JS);
    final FakeCommandExecutor git = new FakeCommandExecutor(128, "", "not a git repository");

    assertThat(paths(git, Set.of(AnalysisLanguage.JAVASCRIPT))).containsExactly(APP_JS);
  }

  private void write(final String path) throws IOException {
    write(path, SOURCE);
  }

  private void write(final String path, final String text) throws IOException {
    final Path file = root.resolve(path);
    Files.createDirectories(file.getParent());
    Files.writeString(file, text);
  }

  private List<String> paths(final Set<AnalysisLanguage> languages) {
    return paths(new ProcessCommandExecutor(), languages);
  }

  private List<String> paths(
      final CommandExecutor executor,
      final Set<AnalysisLanguage> languages
  ) {
    return new FileSystemSourceUnits(executor)
        .read(root, languages).stream().map(SourceUnit::path).toList();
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
