package dev.ward.application.gate;

import static dev.ward.ProjectFixtures.PLAIN_POM;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.ward.domain.FakeCommandExecutor;
import dev.ward.domain.config.WardException;
import dev.ward.domain.gate.CheckReport;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** {@code --gate}: named checks run alone, whatever their profiles or enabled flag. */
class CheckServiceNamedGateTest {
  static final List<String> COVERAGE = List.of("make", "coverage");
  static final String ROOT = """
      version = 2
      [checks.tests]
      command = "make tests"
      [checks.coverage]
      command = "make coverage"
      profiles = ["ci"]
      [checks.vulnerabilities]
      enabled = false
      command = "make vulns"
      """;
  private static final List<String> TESTS = List.of("make", "tests");
  private static final List<String> VULNERABILITIES = List.of("make", "vulns");
  private static final String README = "README.md";

  @TempDir Path dir;

  private final FakeCommandExecutor executor = new FakeCommandExecutor(0, "", "");

  @Test
  void onlyTheNamedGateRunsEvenOutsideTheDefaultProfile() throws IOException {
    mavenProject();

    final CheckReport report = run(Set.of("coverage"));

    assertThat(report.passed()).isTrue();
    assertThat(executor.commands).containsExactly(COVERAGE);
  }

  @Test
  void severalNamedGatesRunInConfigurationOrder() throws IOException {
    mavenProject();

    run(Set.of("coverage", "tests"));

    assertThat(executor.commands).containsExactly(TESTS, COVERAGE);
  }

  @Test
  void aDisabledGateRunsWhenNamed() throws IOException {
    mavenProject();

    run(Set.of("vulnerabilities"));

    assertThat(executor.commands).containsExactly(VULNERABILITIES);
  }

  @Test
  void anUnknownNameFailsAndListsTheAvailableChecks() throws IOException {
    mavenProject();

    assertThatThrownBy(() -> run(Set.of("foo")))
        .isInstanceOf(WardException.class)
        .hasMessageContaining("foo")
        .hasMessageContaining("tests")
        .hasMessageContaining("coverage")
        .hasMessageContaining("vulnerabilities");
    assertThat(executor.commands).isEmpty();
  }

  @Test
  void withPathsOnlyTheNamedGateRuns() throws IOException {
    mavenProject();
    write(README, "x");

    CheckServiceFixtures.checks(executor)
        .checkPartial(dir, List.of(dir.resolve(README)), options(Set.of("coverage")));

    assertThat(executor.commands).containsExactly(COVERAGE);
  }

  private CheckReport run(final Set<String> gates) {
    return CheckServiceFixtures.checks(executor).checkWith(dir, options(gates));
  }

  static CheckRunOptions options(final Set<String> gates) {
    return new CheckRunOptions(List.of(), CheckProgressListener.NO_OP, false, Set.of(), 1, gates);
  }

  private void mavenProject() throws IOException {
    write("pom.xml", PLAIN_POM);
    write("ward.toml", ROOT);
  }

  private void write(final String name, final String content) throws IOException {
    final Path file = dir.resolve(name);
    Files.createDirectories(file.getParent());
    Files.writeString(file, content);
  }
}
