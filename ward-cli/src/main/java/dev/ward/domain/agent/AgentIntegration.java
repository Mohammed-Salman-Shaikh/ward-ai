package dev.ward.domain.agent;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/** An agent integration that writes project-local hook and instruction files. */
public interface AgentIntegration extends AgentAdapter, IntegrationState {
  /**
   * Installs or refreshes the integration under {@code projectRoot}, or removes its Ward-owned
   * files when {@code remove}.
   */
  IntegrationResult integrate(Path projectRoot, boolean remove);

  /**
   * Describes, without writing, every file that installing or refreshing this integration would
   * create, modify, or remove, including user-owned conflicts.
   */
  List<PlannedFileChange> plan(Path projectRoot);

  /**
   * Describes, without writing, what {@code request} would change under {@code root}. Integrations
   * that do not install nested projects at the repository root ignore the project path.
   */
  default List<PlannedFileChange> plan(final Path root, final IntegrationRequest request) {
    return plan(root);
  }

  /**
   * Returns whether a nested Ward project is installed at the repository root, where agent sessions
   * start, rather than in the project directory; the default is false.
   */
  default boolean installsAtRepositoryRoot() {
    return false;
  }

  /**
   * Returns whether the agent has a hook event that fires on a submitted prompt and can reject it,
   * so that {@link IntegrationRequest#promptHook()} installs something, as {@link SupportedAgents}
   * lists.
   */
  default boolean supportsPromptHook() {
    return SupportedAgents.promptHookIds().contains(id());
  }

  /** Returns what the installed integration enforces; the default is nothing. */
  default Set<IntegrationCapability> capabilities() {
    return Set.of();
  }

  /** Installs, refreshes, or removes the integration as requested. */
  default IntegrationResult integrate(final Path projectRoot, final IntegrationRequest request) {
    return integrate(projectRoot, request.remove());
  }
}
