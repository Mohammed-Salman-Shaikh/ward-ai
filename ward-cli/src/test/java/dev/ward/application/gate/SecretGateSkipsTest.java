package dev.ward.application.gate;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.port.AnalysisFailedException;
import dev.ward.analysis.domain.rule.RuleMatcher;
import dev.ward.analysis.domain.rule.TextCompiledRule;
import dev.ward.analysis.domain.rule.check.SecretScanCheck;
import dev.ward.domain.config.SecretsOptions;
import dev.ward.domain.gate.GateResult;
import dev.ward.domain.gate.GateStatus;
import dev.ward.infrastructure.rule.DeclarativeRuleMatcher;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The {@code secrets} gate reports what it could not scan as warnings: a file too large to scan,
 * and a rule over its work budget on a file. Neither fails the gate.
 */
final class SecretGateSkipsTest extends SecretGateTestSupport {
  private static final String SLOW = "src/slow.txt";

  @Test
  void aTextFileOverTheLimitIsOneWarningAndTheGateStillPasses() throws IOException {
    writeLarge("big/data.txt");

    final GateResult result = run(SecretsOptions.NONE, List.of());

    assertThat(result.status()).isEqualTo(GateStatus.PASSED);
    assertThat(result.warnings()).isEqualTo(1);
    assertThat(result.stderr()).contains("big/data.txt").containsOnlyOnce("big/data.txt");
  }

  @Test
  void aBinaryFileOverTheLimitIsOneWarningAndTheGateStillPasses() throws IOException {
    final Path file = root.resolve("native/libcrypto.a");
    Files.createDirectories(file.getParent());
    final byte[] bytes = new byte[OVER_LIMIT];
    Files.write(file, bytes);

    final GateResult result = run(SecretsOptions.NONE, List.of());

    assertThat(result.status()).isEqualTo(GateStatus.PASSED);
    assertThat(result.warnings()).isEqualTo(1);
    assertThat(result.stderr()).containsOnlyOnce("native/libcrypto.a");
  }

  @Test
  void aSmallBinaryFileIsSkippedWithoutAWarning() throws IOException {
    final Path file = root.resolve("img/logo.bin");
    Files.createDirectories(file.getParent());
    Files.write(file, new byte[] {1, 0, 2, 0});

    final GateResult result = run(SecretsOptions.NONE, List.of());

    assertThat(result.status()).isEqualTo(GateStatus.PASSED);
    assertThat(result.warnings()).isZero();
  }

  @Test
  void anOversizedFileDoesNotHideTheFindingsOfTheOthers() throws IOException {
    writeLarge("big/data.txt");
    write(CONFIG, TOKEN_LINE);

    final GateResult result = run(SecretsOptions.NONE, List.of());

    assertThat(result.status()).isEqualTo(GateStatus.FAILED);
    assertThat(onlyFinding(result).file()).isEqualTo(CONFIG);
    assertThat(result.stderr()).contains("big/data.txt");
  }

  @Test
  void aRuleOverItsWorkBudgetIsSkippedForThatFileWithAWarningNamingBoth() throws IOException {
    write(SLOW, "text\n");
    write(CONFIG, TOKEN_LINE);

    final GateResult result = runWithSlowRule();

    assertThat(result.status()).isEqualTo(GateStatus.FAILED);
    assertThat(onlyFinding(result).file()).isEqualTo(CONFIG);
    assertThat(result.warnings()).isEqualTo(1);
    assertThat(result.stderr())
        .containsOnlyOnce(SLOW)
        .contains("ward:secrets/github-pat")
        .contains("work budget");
  }

  @Test
  void aRuleOverItsWorkBudgetAloneLeavesThePassStatus() throws IOException {
    write(SLOW, "text\n");

    final GateResult result = runWithSlowRule();

    assertThat(result.status()).isEqualTo(GateStatus.PASSED);
    assertThat(result.warnings()).isEqualTo(1);
  }

  private GateResult runWithSlowRule() {
    return run(SecretsOptions.NONE, List.of());
  }

  @Override
  protected AnalysisPorts ports() {
    final AnalysisPorts base = super.ports();
    final RuleMatcher slow = new SlowOnOneFile(new DeclarativeRuleMatcher())::compile;
    return new AnalysisPorts(
        base.rules(),
        slow,
        base.sources(),
        base.frontends(),
        base.caches(),
        base.codec(),
        base.engineVersion(),
        base.dependencies(),
        base.nativeTypeFacts()
    );
  }

  /** Makes the GitHub token rule go over its budget on {@link #SLOW}, as a test double. */
  private record SlowOnOneFile(RuleMatcher delegate) {
    dev.ward.analysis.domain.rule.CompiledRule compile(
        final dev.ward.analysis.domain.rule.RuleDefinition definition
    ) {
      final dev.ward.analysis.domain.rule.CompiledRule real = delegate.compile(definition);
      if (!"ward:secrets/github-pat".equals(definition.id())
          || !(real instanceof TextCompiledRule)) {
        return real;
      }
      return (dev.ward.analysis.domain.rule.CompiledRule)
          Proxy.newProxyInstance(
              getClass().getClassLoader(),
              new Class<?> [] {TextCompiledRule.class},
              (proxy, method, args) -> {
                if ("textMatches".equals(method.getName())
                    && SLOW.equals(((dev.ward.analysis.domain.ir.TextFile)args[0]).path())) {
                  throw new AnalysisFailedException(SecretScanCheck.OVER_BUDGET);
                }
                try {
                  return method.invoke(real, args);
                } catch (final InvocationTargetException exception) {
                  throw exception.getCause();
                }
              }
          );
    }
  }
}
