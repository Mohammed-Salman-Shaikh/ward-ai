package dev.ward.analysis.domain.rule.check;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.rule.RuleMatch;
import dev.ward.analysis.frontend.antlr.AntlrLanguageFrontend;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The shell option is reported only where an object reaches a call that starts a process. */
class NodeShellOptionCheckTest {
  private static final String IMPORT = "import { spawn } from 'node:child_process';\n";

  @Test
  void anOptionsObjectOfAProcessCallIsReported() {
    assertThat(found(IMPORT + "spawn(c, [], { shell: true });")).hasSize(1);
    assertThat(found(IMPORT + "spawn(c, [], { shell: '/bin/sh' });")).hasSize(1);
  }

  @Test
  void anOptionsObjectKeptInAConstIsFollowedToTheCall() {
    assertThat(found(IMPORT + "const o = { shell: true }; spawn(c, [], o);")).hasSize(1);
    assertThat(found(IMPORT + "const o = { shell: true }; log(o);")).isEmpty();
  }

  @Test
  void aQualifiedCallOfAnAliasedImportIsReported() {
    assertThat(
        found("import * as cp from 'child_process';\ncp.execSync(c, { shell: true });")
    ).hasSize(1);
    assertThat(found("import execa from 'execa';\nexeca(c, [], { shell: true });")).hasSize(1);
  }

  @Test
  void aFileThatImportsNeitherModuleIsNotReported() {
    assertThat(found("spawn(c, [], { shell: true });")).isEmpty();
  }

  @Test
  void aShellKeyOfAnotherObjectOrCallIsNotReported() {
    assertThat(found(IMPORT + "const a = { shell: 'bash' };")).isEmpty();
    assertThat(found(IMPORT + "render(code, { shell: true });")).isEmpty();
    assertThat(found(IMPORT + "spawn(c, [], { shell: false });")).isEmpty();
  }

  private static List<RuleMatch> found(final String source) {
    final SourceUnit unit = new SourceUnit("src/a.ts", AnalysisLanguage.TYPESCRIPT, source);
    return new NodeShellOptionCheck("m").matches(new AntlrLanguageFrontend().parse(unit).tree());
  }
}
