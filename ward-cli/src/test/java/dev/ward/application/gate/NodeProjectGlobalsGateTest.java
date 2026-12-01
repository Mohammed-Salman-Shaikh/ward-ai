package dev.ward.application.gate;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.frontend.antlr.AntlrLanguageFrontend;
import dev.ward.infrastructure.rule.BundledRuleMatchers;
import dev.ward.domain.config.GateConfiguration;
import dev.ward.domain.gate.Finding;
import dev.ward.domain.gate.GateResult;
import dev.ward.domain.project.BuildTool;
import dev.ward.domain.project.Framework;
import dev.ward.domain.project.Language;
import dev.ward.domain.project.Project;
import dev.ward.domain.project.TaskRunner;
import dev.ward.infrastructure.analysis.GateFrontends;
import dev.ward.infrastructure.process.ProcessCommandExecutor;
import dev.ward.infrastructure.rule.ClasspathRuleSource;
import dev.ward.infrastructure.rule.FileAnalysisCache;
import dev.ward.infrastructure.rule.FileSystemSourceUnits;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The globals a Node project declares outside its sources reach {@code no-undef} (#965). */
class NodeProjectGlobalsGateTest {
  private static final String NO_UNDEF = "ward:typescript/no-undef";
  private static final String USE = "if (__DEV__) { console.log(Thenable); }\nexport {};\n";

  @TempDir Path root;

  @Test
  void aNameFromAScriptDeclarationFileIsDefined() throws IOException {
    write("types/env.d.ts", "declare const __DEV__: boolean;\ninterface Thenable<T> {}\n");
    write("src/app.ts", USE);

    assertThat(undefined()).isEmpty();
  }

  @Test
  void aNameFromADeclareGlobalBlockOfAModuleDeclarationFileIsDefined() throws IOException {
    write(
        "types/env.d.ts",
        "export {};\ndeclare global { var __DEV__: boolean; interface Thenable<T> {} }\n"
    );
    write("src/app.ts", USE);

    assertThat(undefined()).isEmpty();
  }

  @Test
  void aModuleDeclarationFileDeclaresNothingGlobalOutsideItsGlobalBlock() throws IOException {
    write("types/env.d.ts", "export declare const __DEV__: boolean;\nexport {};\n");
    write("src/app.ts", USE);

    assertThat(undefined()).containsExactlyInAnyOrder("__DEV__", "Thenable");
  }

  @Test
  void anotherNameIsStillUndefined() throws IOException {
    write("types/env.d.ts", "declare const __DEV__: boolean;\n");
    write("src/app.ts", "if (__DEV__) { missing(); }\n");

    assertThat(undefined()).containsExactly("missing");
  }

  @Test
  void globalsOfAFlatEslintConfigAreDefined() throws IOException {
    write(
        "eslint.config.mjs",
        "export default [{ languageOptions: { globals: { __DEV__: 'readonly', Thenable: true,"
            + " gone: 'off', ...globals.node } } }];\n"
    );
    write("src/app.ts", USE + "gone();\n");

    assertThat(undefined()).containsExactly("gone");
  }

  @Test
  void globalsOfALegacyEslintConfigAndOfBiomeAreDefined() throws IOException {
    write(".eslintrc.json", "{ \"globals\": { \"__DEV__\": \"writable\" } }\n");
    write("biome.json", "{ \"javascript\": { \"globals\": [\"Thenable\"] } }\n");
    write("src/app.ts", USE);

    assertThat(undefined()).isEmpty();
  }

  @Test
  void aTestFrameworkConfigDefinesItsGlobalsInEveryFile() throws IOException {
    write("src/app.ts", "expect(1);\nit('a', () => {});\n");
    assertThat(undefined()).containsExactlyInAnyOrder("expect", "it");

    write("jest.config.js", "module.exports = {};\n");
    assertThat(undefined()).isEmpty();
  }

  @Test
  void tsconfigTypesThatNameATestFrameworkDefineItsGlobals() throws IOException {
    write("tsconfig.json", "{ \"compilerOptions\": { \"types\": [\"node\", \"jest\"] } }\n");
    write("src/app.ts", "expect(1);\n");

    assertThat(undefined()).isEmpty();
  }

  @Test
  void aChangedDeclarationIsSeenAgainByTheCachedRun() throws IOException {
    write("types/env.d.ts", "declare const __DEV__: boolean;\ninterface Thenable<T> {}\n");
    write("src/app.ts", USE);
    assertThat(undefined()).isEmpty();

    write("types/env.d.ts", "declare const __DEV__: boolean;\n");
    assertThat(undefined()).containsExactly("Thenable");
  }

  private void write(final String path, final String text) throws IOException {
    final Path file = root.resolve(path);
    Files.createDirectories(file.getParent());
    Files.writeString(file, text);
  }

  /** The names that no-undef reports, after a run through the real frontends and the cache. */
  private List<String> undefined() {
    final GateResult result = gate().execute(project());
    return result.findings().items().stream()
        .map(Finding::message)
        .map(message -> message.substring(1, message.indexOf('\'', 1)))
        .toList();
  }

  private static dev.ward.domain.gate.QualityGate gate() {
    final GateConfiguration check =
        new GateConfiguration(
            "structure",
            "ward",
            true,
            List.of(),
            Set.of(),
            null,
            null,
            null,
            null,
            List.of(NO_UNDEF),
            null,
            List.of(),
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null
        );
    return AnalysisGates.create(check, ports());
  }

  private static AnalysisPorts ports() {
    return new AnalysisPorts(
        new ClasspathRuleSource(),
        BundledRuleMatchers.create(),
        new FileSystemSourceUnits(new ProcessCommandExecutor()),
        GateFrontends.create(new AntlrLanguageFrontend()),
        projectRoot -> new FileAnalysisCache(projectRoot.resolve(".ward/cache/analysis")),
        AnalysisCacheFixtures.codec(),
        "test",
        DependencyAdapters.none(),
        (unused, classpath) -> Map.of()
    );
  }

  private Project project() {
    return new Project(
        root,
        Language.TYPESCRIPT,
        BuildTool.NPM,
        Framework.NONE,
        false,
        root,
        Set.of(),
        null,
        TaskRunner.NONE,
        null
    );
  }
}
