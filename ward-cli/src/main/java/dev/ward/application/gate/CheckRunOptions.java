package dev.ward.application.gate;

import java.util.List;
import java.util.Set;

/**
 * How a check selects and runs its gates.
 *
 * @param profiles the profiles to select; empty selects the {@code default} profile
 * @param listener receives progress as each gate starts and finishes
 * @param failFast whether to stop after the first failing gate
 * @param excludedGates gate IDs to leave out after profile selection
 * @param jobs how many gates may run at once; 1 runs them one after another
 * @param gates names of the checks to run alone, ignoring profiles; empty selects by profile
 */
public record CheckRunOptions(
    List<String> profiles,
    CheckProgressListener listener,
    boolean failFast,
    Set<String> excludedGates,
    int jobs,
    Set<String> gates
) {
  /** Creates options that select the gates by profile. */
  public CheckRunOptions(
      final List<String> profiles,
      final CheckProgressListener listener,
      final boolean failFast,
      final Set<String> excludedGates,
      final int jobs
  ) {
    this(profiles, listener, failFast, excludedGates, jobs, Set.of());
  }

  /** Creates options that run the gates one after another. */
  public CheckRunOptions(
      final List<String> profiles,
      final CheckProgressListener listener,
      final boolean failFast,
      final Set<String> excludedGates
  ) {
    this(profiles, listener, failFast, excludedGates, 1);
  }

  /** Copies the collections so later changes by the caller do not affect the run. */
  public CheckRunOptions {
    profiles = List.copyOf(profiles);
    excludedGates = Set.copyOf(excludedGates);
    gates = Set.copyOf(gates);
  }

  /** Returns these options naming {@code names} instead of the current gates. */
  public CheckRunOptions withGates(final Set<String> names) {
    return new CheckRunOptions(profiles, listener, failFast, excludedGates, jobs, names);
  }
}
