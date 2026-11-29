package dev.ward.infrastructure.cli;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.JsonTree;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import org.junit.jupiter.api.Test;

class WardCliMaxFindingsTest extends WardCliIntegrationSupport {
  private static final int FOUND = 51;
  private static final int DEFAULT_LIMIT = 50;
  private static final int TEN = 10;
  private static final int FIVE = 5;
  private static final String MAX = "--max-findings";
  private static final String FINDINGS = "findings";
  private static final String SARIF = "sarif";

  private void configure(final String topLevel) throws IOException {
    final Path script = project.resolve("fake-tsc");
    Files.writeString(
        script,
        "#!/bin/sh\nfor i in $(seq 1 "
            + FOUND
            + "); do\n  echo \"src/Foo.java($i,1): error TS2322: Type mismatch.\"\ndone\nexit 1\n"
    );
    Files.setPosixFilePermissions(script, PosixFilePermissions.fromString("rwxr-xr-x"));
    Files.writeString(
        project.resolve(WARD_TOML),
        "version = 2\n" + topLevel + "[checks.tsc]\nuses = \"tsc\"\ncommand = [\"./fake-tsc\"]\n"
    );
  }

  private JsonTree json(final String... extra) {
    final String[] args = new String[5 + extra.length];
    args[0] = CHECK;
    args[1] = FORMAT_OPTION;
    args[2] = JSON;
    args[3] = "-C";
    args[4] = project.toString();
    System.arraycopy(extra, 0, args, 5, extra.length);
    run(args);
    return JsonTree.parse(out.toString()).get(CHECKS).get(0);
  }

  @Test
  void defaultListsFiftyAndCountsAll() throws IOException {
    configure("");

    final JsonTree check = json();

    assertThat(check.get(FINDINGS).size()).isEqualTo(DEFAULT_LIMIT);
    assertThat(check.get("findingsTotal").asInt()).isEqualTo(FOUND);
  }

  @Test
  void zeroListsAllInJsonAndSarif() throws IOException {
    configure("");

    assertThat(json(MAX, "0").get(FINDINGS).size()).isEqualTo(FOUND);

    out.getBuffer().setLength(0);
    run(CHECK, FORMAT_OPTION, SARIF, MAX, "0", "-C", project.toString());
    assertThat(JsonTree.parse(out.toString()).get("runs").get(0).get("results").size())
        .isEqualTo(FOUND);
  }

  @Test
  void textListsTheLimitAndSaysHowManyMore() throws IOException {
    configure("");

    run(CHECK, MAX, "10", "-C", project.toString());

    assertThat(out.toString()).contains("… 41 more");
    assertThat(out.toString().lines().filter(l -> l.contains("TS2322")).count()).isEqualTo(TEN);
  }

  @Test
  void commandLineWinsOverWardToml() throws IOException {
    configure("max-findings = 0\n");

    assertThat(json().get(FINDINGS).size()).isEqualTo(FOUND);

    out.getBuffer().setLength(0);
    assertThat(json(MAX, "5").get(FINDINGS).size()).isEqualTo(FIVE);
  }

  @Test
  void negativeValueIsAUsageError() throws IOException {
    configure("");

    assertThat(run(CHECK, MAX, "-1", "-C", project.toString())).isEqualTo(ExitCodes.ERROR);
    assertThat(err.toString()).contains(MAX);
  }
}
