package dev.ward.analysis.domain.port;

import java.util.function.Supplier;

/**
 * Observes the work done on one file, so a caller can time it. The observer never changes what the
 * work returns or throws, and it may be called from several threads at once.
 */
public interface FileWork {
  /** The part of the analysis that a unit of work belongs to. */
  enum Phase {
    /** Parsing a file and summarizing it for the dependency graph. */
    PARSE,
    /** Running the rules over a file. */
    ANALYSIS
  }

  /** Returns the observer that times nothing. */
  static FileWork none() {
    return new UntimedFileWork();
  }

  /**
   * Runs {@code work} for the file at the project-relative {@code path} and returns its result.
   * {@code label} names the part of the work, such as a rule id; it never holds source text.
   */
  <T> T time(String path, Phase phase, String label, Supplier<T> work);

  /**
   * Runs {@code wait}, which blocks the calling thread on work of other files, such as a lock. An
   * observer does not charge that time to the file the thread is working on.
   */
  default void waiting(final Runnable wait) {
    wait.run();
  }

  /** Like {@link #time(String, Phase, String, Supplier)} for work with no result. */
  default void time(final String path, final Phase phase, final String label, final Runnable work) {
    time(
        path,
        phase,
        label,
        () -> {
          work.run();
          return null;
        }
    );
  }
}
