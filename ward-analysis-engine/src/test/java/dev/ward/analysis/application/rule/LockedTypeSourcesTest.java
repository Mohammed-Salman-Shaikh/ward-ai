package dev.ward.analysis.application.rule;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.locks.ReentrantLock;
import org.junit.jupiter.api.Test;

class LockedTypeSourcesTest {
  @Test
  void aFileTellsTheObserverThatItIsWaitingForTheTypeLock() {
    final CountingFileWork counting = new CountingFileWork();

    LockedTypeSources.lockWaiting(new ReentrantLock(), counting);

    assertThat(counting.waits()).isEqualTo(1);
  }
}
