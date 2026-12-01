package dev.ward.infrastructure.cli;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.JsonTree;
import java.io.IOException;
import java.nio.file.Files;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;

/** {@code ward check --verbose} with the {@code ward} gate names its stages and slowest files. */
@DisabledOnOs(OS.WINDOWS)
class WardCliVerboseStagesTest extends WardCliIntegrationSupport {
  private static final String VERBOSE = "--verbose";
  private static final String ORDER = "src/main/java/com/acme/order.java";
  private static final String CUSTOMER = "src/main/java/com/acme/customer.java";

  @BeforeEach
  void configure() throws IOException {
    Files.writeString(project.resolve(WARD_TOML), """
        version = 2
        [checks.ward]
        uses = "ward"
        rules = ["ward:java/type-name"]
        """);
    write(ORDER, "package com.acme;\n\nclass order {}\n");
    write(CUSTOMER, "package com.acme;\n\nclass customer {}\n");
  }

  @Test
  void verboseAfterTheSubcommandEnablesTheDiagnostics() {
    run(CHECK, VERBOSE, "-C", project.toString(), FORMAT_OPTION, JSON);

    assertThat(err.toString()).contains("event=command-start");
  }

  @Test
  void wardGateLogsOneLinePerStageAndTheSlowestFilesAndKeepsStdoutJson() {
    run(CHECK, VERBOSE, "-C", project.toString(), FORMAT_OPTION, JSON);

    final String log = err.toString();
    assertThat(log)
        .contains("stage reading sources took ")
        .contains("stage taint summaries took ")
        .contains("stage unit keys took ")
        .contains("stage cache read took ")
        .contains("stage analysis took ")
        .contains("stage project-wide rules took ")
        .contains("slowest files");
    assertThat(log.lines().filter(line -> line.contains("file=src/main/java/com/acme/")))
        .hasSize(2)
        .allMatch(line -> line.contains("parse=") && line.contains("analysis="));
    assertThat(JsonTree.parse(out.toString()).get(STATUS).asString()).isEqualTo("FAILED");
  }

  @Test
  void withoutVerboseNoStageLineIsPrinted() {
    run(CHECK, "-C", project.toString(), FORMAT_OPTION, JSON);

    assertThat(err.toString()).doesNotContain("stage ").doesNotContain("slowest files");
  }

  private void write(final String relative, final String content) throws IOException {
    Files.createDirectories(project.resolve(relative).getParent());
    Files.writeString(project.resolve(relative), content);
  }
}
