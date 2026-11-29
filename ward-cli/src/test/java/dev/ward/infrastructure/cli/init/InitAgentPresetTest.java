package dev.ward.infrastructure.cli.init;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.rule.RuleDefinition;
import dev.ward.analysis.domain.rule.RulePreset;
import dev.ward.application.gate.RuleConfigFile;
import dev.ward.application.gate.RuleSelection;
import dev.ward.infrastructure.cli.ExitCodes;
import dev.ward.infrastructure.init.dotnet.DotnetBuildToolConfigurator;
import dev.ward.infrastructure.rule.ClasspathRuleSource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.tomlj.Toml;
import org.tomlj.TomlArray;
import org.tomlj.TomlParseResult;
import org.tomlj.TomlTable;

/** The scenarios of the {@code agent} preset (#795). */
class InitAgentPresetTest {
  private static final List<RuleDefinition> CATALOG = new ClasspathRuleSource().load().rules();
  private static final Map<String, RuleDefinition> BY_ID =
      CATALOG.stream()
          .collect(Collectors.toMap(RuleDefinition::id, Function.identity(), (a, b) -> a));
  private static final String YES = "--yes";
  private static final String PRESET = "--preset";
  private static final String INTEGRATION = "--integration";
  private static final String NONE = "none";
  private static final String RULES_FILE = "ward-rules.toml";
  private static final String POM = "pom.xml";

  @TempDir Path root;
  @TempDir Path strictRoot;

  @Test
  @DisplayName("a Maven project enables every security rule of strict and the style of standard")
  void aMavenProjectEnablesTheSecurityOfStrictAndTheStyleOfStandard() throws IOException {
    // Given ward init --preset agent --yes on a Maven project
    final InitCommandFixture init = new InitCommandFixture(root);

    // When it runs
    final int exit = init.run("", PRESET, "agent", YES, INTEGRATION, NONE);

    // Then the rules file selects the strict security and reliability rules and standard's style
    assertThat(exit).as(init.output()).isEqualTo(ExitCodes.OK);
    final TomlParseResult rules = Toml.parse(root.resolve(RULES_FILE));
    assertThat(rules.getString("select.preset")).isEqualTo("agent");
    final List<String> languages = strings(rules.getArray("select.languages"));
    final Set<String> agent = selected("agent", languages);
    final Set<String> strict = selected("strict", languages);
    final Set<String> standard = selected("standard", languages);
    assertThat(agent).containsAll(inCategories(strict, RulePreset.AGENT_STRICT_CATEGORIES));
    assertThat(inCategories(agent, Set.of("security")))
        .isNotEmpty()
        .isEqualTo(inCategories(strict, Set.of("security")));
    assertThat(strict).containsAll(agent);
    assertThat(inCategories(agent, RulePreset.AGENT_STANDARD_CATEGORIES))
        .isEqualTo(inCategories(standard, RulePreset.AGENT_STANDARD_CATEGORIES));
    assertThat(agent.size()).isGreaterThan(standard.size()).isLessThan(strict.size());
  }

  @Test
  @DisplayName("the coverage and mutation minimums equal those of strict")
  void theCoverageAndMutationMinimumsEqualThoseOfStrict() throws IOException {
    // Given the same Maven project set up once with agent and once with strict
    final InitCommandFixture agent = new InitCommandFixture(root);
    final InitCommandFixture strict = new InitCommandFixture(strictRoot);

    // When both run
    assertThat(agent.run("", PRESET, "agent", YES, INTEGRATION, NONE))
        .as(agent.output())
        .isEqualTo(ExitCodes.OK);
    assertThat(strict.run("", PRESET, "strict", YES, INTEGRATION, NONE))
        .as(strict.output())
        .isEqualTo(ExitCodes.OK);

    // Then the coverage and mutation checks, and the PIT threshold of the build, are the same
    for (final String gate : List.of("coverage", "mutation")) {
      assertThat(section(agent.configuration(), gate))
          .isNotEmpty()
          .isEqualTo(section(strict.configuration(), gate));
    }
    assertThat(Files.readString(root.resolve(POM)))
        .contains("<mutationThreshold>60</mutationThreshold>")
        .isEqualTo(Files.readString(strictRoot.resolve(POM)));
  }

  @Test
  @DisplayName("the dependency gates are added and the edit hook stays fast")
  void theDependencyGatesAreAddedAndTheEditHookStaysFast() throws IOException {
    final InitCommandFixture init = new InitCommandFixture(root);

    final int exit = init.run("", PRESET, "agent", YES, INTEGRATION, NONE);

    assertThat(exit).as(init.output()).isEqualTo(ExitCodes.OK);
    final TomlTable checks = Toml.parse(init.configuration()).getTable("checks");
    assertThat(checks.keySet())
        .contains("build-policy", "vulnerabilities", "license", "dependency-trust", "mutation");
    assertThat(strings(checks.getArray("dependency-trust.profiles")))
        .containsExactly("pre-push", "ci");
    assertThat(checks.getString("dependency-trust.uses")).isEqualTo("dependency-trust");
    assertThat(
        checks.keySet().stream()
            .filter(id -> strings(checks.getArray(id + ".profiles")).contains("edit"))
            .collect(Collectors.toSet())
    )
        .containsExactlyInAnyOrder("ward-format", "ward");
  }

  @Test
  @DisplayName("a language without the preset fails and names the supported languages")
  void aLanguageWithoutThePresetFailsAndNamesTheSupportedLanguages() throws IOException {
    // Given a C# project, whose rules have no complete strict set
    Files.writeString(root.resolve("App.csproj"), "<Project Sdk=\"Microsoft.NET.Sdk\"/>");
    Files.writeString(root.resolve("Program.cs"), "System.Console.WriteLine(1);\n");
    final InitCommandFixture init =
        InitCommandFixture.repository(root, new DotnetBuildToolConfigurator(), "dotnet");

    // When init runs with the agent preset
    final int exit = init.run("", PRESET, "agent", YES);

    // Then it fails, names the supported languages and writes nothing
    assertThat(exit).isEqualTo(ExitCodes.ERROR);
    assertThat(init.output())
        .contains("agent is not available yet")
        .contains("Java, Kotlin, TypeScript, JavaScript, Python and Swift");
    assertThat(root.resolve("ward.toml")).doesNotExist();
  }

  private static Set<String> selected(final String preset, final List<String> languages) {
    final RuleSelection.Result result =
        RuleSelection.selected(
            new RuleConfigFile.Select(preset, languages, List.of(), List.of(), List.of()),
            CATALOG
        );
    assertThat(result.problems()).isEmpty();
    return result.ids();
  }

  private static Set<String> inCategories(final Set<String> ids, final Set<String> categories) {
    return ids.stream()
        .filter(id -> categories.contains(BY_ID.get(id).category()))
        .collect(Collectors.toSet());
  }

  private static List<String> strings(final TomlArray array) {
    return array.toList().stream().map(String::valueOf).toList();
  }

  /** Returns the {@code [checks.<gate>]} table of {@code toml}, up to the next table. */
  private static String section(final String toml, final String gate) {
    final Matcher matcher =
        Pattern.compile("(?ms)^\\[checks\\." + gate + "\\]\\n.*?(?=^\\[|\\z)").matcher(toml);
    return matcher.find() ? matcher.group() : "";
  }
}
