package dev.ward.application.gate;

import java.util.logging.Level;
import java.util.logging.Logger;

/** Stage timings of the analysis gate, for troubleshooting a slow cold run; stderr only. */
final class StageLog {
  private static final Logger LOG = Logger.getLogger(StageLog.class.getName());
  private static final long NANOS_PER_MILLI = 1_000_000L;

  private StageLog() {}

  /** Tells how long the summaries of {@code files} took since {@code started}. */
  static void summaries(final int files, final long started) {
    if (LOG.isLoggable(Level.FINE)) {
      LOG.log(
          Level.FINE,
          "taint summaries of {0} files took {1} ms",
          new Object[] {files, (System.nanoTime() - started) / NANOS_PER_MILLI}
      );
    }
  }
}
