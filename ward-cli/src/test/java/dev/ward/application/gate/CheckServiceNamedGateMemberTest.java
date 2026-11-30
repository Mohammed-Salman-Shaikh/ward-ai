package dev.ward.application.gate;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.domain.FakeCommandExecutor;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** {@code --gate} in a workspace: a member runs the named checks it defines and no others. */
class CheckServiceNamedGateMemberTest {
  private static final String COVERAGE = "coverage";

  @TempDir Path dir;

  private final FakeCommandExecutor executor = new FakeCommandExecutor(0, "", "");

  @Test
  void aMemberWithoutTheNamedGateIsSkipped() throws IOException {
    workspace("version = 2\n[checks.lint]\ncommand = \"make lint\"\n");

    run();

    assertThat(executor.commands).containsExactly(CheckServiceNamedGateTest.COVERAGE);
    assertThat(executor.workingDirectories).containsExactly(dir);
  }

  @Test
  void aMemberThatDefinesTheNamedGateRunsIt() throws IOException {
    workspace("version = 2\n[checks.coverage]\ncommand = \"make api-cov\"\n");

    run();

    assertThat(executor.commands)
        .containsExactly(CheckServiceNamedGateTest.COVERAGE, List.of("make", "api-cov"));
  }

  private void run() {
    CheckServiceFixtures.checks(executor)
        .checkWith(dir, CheckServiceNamedGateTest.options(Set.of(COVERAGE)));
  }

  private void workspace(final String memberToml) throws IOException {
    Files.createDirectories(dir.resolve(".git"));
    write("package.json", "{\"name\": \"repo\", \"workspaces\": [\"apps/*\"]}");
    write("turbo.json", "{\"tasks\": {}}");
    write("ward.toml", CheckServiceNamedGateTest.ROOT);
    write("apps/api/package.json", "{\"name\": \"api\"}");
    write("apps/api/pom.xml", "<project><artifactId>api</artifactId></project>");
    write("apps/api/ward.toml", memberToml);
  }

  private void write(final String name, final String content) throws IOException {
    final Path file = dir.resolve(name);
    Files.createDirectories(file.getParent());
    Files.writeString(file, content);
  }
}
