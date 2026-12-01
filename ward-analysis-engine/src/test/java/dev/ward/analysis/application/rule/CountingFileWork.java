package dev.ward.analysis.application.rule;

import dev.ward.analysis.domain.port.FileWork;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/** A file-work observer that runs every work item and counts the waits it is told about. */
public final class CountingFileWork implements FileWork {
  private final AtomicInteger waits = new AtomicInteger();

  @Override
  public <T> T time(
      final String path,
      final Phase phase,
      final String label,
      final Supplier<T> work
  ) {
    return work.get();
  }

  @Override
  public void waiting(final Runnable wait) {
    waits.incrementAndGet();
    wait.run();
  }

  /**
   * Returns how many waits were reported.
   *
   * @return the number of waits
   */
  public int waits() {
    return waits.get();
  }
}
