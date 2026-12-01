package dev.ward.analysis.application.rule;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.port.FileWork;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

class LockedTypeSourcesTest {
  @Test
  void aFileTellsTheObserverThatItIsWaitingForTheTypeLock() {
    final AtomicInteger waits = new AtomicInteger();
    final FileWork counting =
        new FileWork() {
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
        };

    LockedTypeSources.lockWaiting(new ReentrantLock(), counting);

    assertThat(waits).hasValue(1);
  }
}
