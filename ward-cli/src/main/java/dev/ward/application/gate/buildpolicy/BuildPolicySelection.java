package dev.ward.application.gate.buildpolicy;

import dev.ward.application.buildpolicy.BuildPolicySetting;
import dev.ward.application.gate.RuleConfigFile;
import dev.ward.domain.buildpolicy.BuildRule;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** The build rules that {@code ward-rules.toml} selects, as the {@code build-policy} gate runs. */
public final class BuildPolicySelection {
  private BuildPolicySelection() {}

  /**
   * Returns the selected build rules of {@code file}; without a file, the {@code strict} rules the
   * gate runs.
   *
   * @param file the rule configuration file, or empty when the project has none
   * @return the selected rules and the problems the file reports for them
   */
  public static Result selected(final Optional<RuleConfigFile> file) {
    if (file.isEmpty()) {
      return new Result(rules(BuildPolicyConfig.defaults()), List.of());
    }
    final BuildPolicyConfig.Resolved resolved = BuildPolicyConfig.resolve(file.get());
    return new Result(rules(resolved.settings()), resolved.problems());
  }

  private static Set<BuildRule> rules(final List<BuildPolicySetting> settings) {
    return settings.stream().map(BuildPolicySetting::rule).collect(Collectors.toSet());
  }

  /**
   * The selected rules and the problems found while selecting them.
   *
   * @param rules the selected build rules
   * @param problems one message per configuration problem
   */
  public record Result(Set<BuildRule> rules, List<String> problems) {
    /** Copies both collections. */
    public Result {
      rules = Set.copyOf(rules);
      problems = List.copyOf(problems);
    }
  }
}
