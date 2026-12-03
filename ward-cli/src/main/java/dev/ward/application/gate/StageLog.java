package dev.ward.application.gate;

import dev.ward.analysis.domain.port.FileWork;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Stage and file timings of the analysis gate, for troubleshooting a slow run; stderr only, and
 * only with {@code --verbose} (the fine level). A line holds a stage name, a project-relative path
 * or a rule id and a duration, never source text. One instance belongs to one run: it times the
 * files, names a file whose work has run too long while the run is still going, and at the end
 * lists the slowest files.
 */
final class StageLog {
  /** A file whose work has run this long without ending is named while the run goes on. */
  static final long SLOW_FILE_SECONDS = 30L;

  private static final Logger LOG = Logger.getLogger(StageLog.class.getName());
  private static final long NANOS_PER_MILLI = 1_000_000L;
  private static final long NANOS_PER_SECOND = 1_000_000_000L;
  private static final long WATCH_SECONDS = 5L;
  private static final int SLOWEST = 10;

  private final boolean active;
  private final SlowFiles files;
  private final ScheduledExecutorService watchdog =
      Executors.newSingleThreadScheduledExecutor(
          task -> {
            final Thread thread = new Thread(task, "ward-slow-file-watch");
            thread.setDaemon(true);
            return thread;
          }
      );

  private StageLog(final boolean active) {
    this.active = active;
    this.files = new SlowFiles(System::nanoTime, SLOW_FILE_SECONDS * NANOS_PER_SECOND);
  }

  /** Returns the log of one run: it records only when the fine level is on. */
  static StageLog forRun() {
    return new StageLog(LOG.isLoggable(Level.FINE));
  }

  /** Returns a log that records nothing. */
  static StageLog quiet() {
    return new StageLog(false);
  }

  /** The observer that the engine tells the time of each file; it times nothing when quiet. */
  FileWork fileWork() {
    return active ? files : FileWork.none();
  }

  /** Tells how long the stage {@code name} took since {@code started}, a {@code nanoTime}. */
  void stage(final String name, final long started) {
    if (active) {
      final long millis = (System.nanoTime() - started) / NANOS_PER_MILLI;
      LOG.fine(() -> "stage " + name + " took " + millis + " ms");
    }
  }

  /** Starts to name the files that run too long; {@link #finish()} ends it. */
  void watch() {
    if (active) {
      watchdog.scheduleWithFixedDelay(
          this::reportOverdue,
          WATCH_SECONDS,
          WATCH_SECONDS,
          TimeUnit.SECONDS
      );
    }
  }

  /** Names each file whose work has run past the threshold and is still running, once. */
  void reportOverdue() {
    for (final SlowFiles.Overdue overdue : files.overdue()) {
      LOG.fine(
          () ->
              "slow file still running file="
                  + overdue.path()
                  + " work="
                  + overdue.label()
                  + " seconds="
                  + overdue.nanos() / NANOS_PER_SECOND
      );
    }
  }

  /** Ends the watch and lists the slowest files with their parse and analysis times. */
  void finish() {
    watchdog.shutdownNow();
    if (active) {
      final List<SlowFiles.FileTime> slowest = files.slowest(SLOWEST);
      LOG.fine(() -> "slowest files " + slowest.size() + " by parse and analysis time");
      for (final SlowFiles.FileTime time : slowest) {
        LOG.fine(
            () ->
                "file="
                    + time.path()
                    + " parse="
                    + time.parse() / NANOS_PER_MILLI
                    + " ms analysis="
                    + time.analysis() / NANOS_PER_MILLI
                    + " ms"
        );
      }
    }
  }
}
