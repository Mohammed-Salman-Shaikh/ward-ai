package dev.ward.application.gate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.ward.analysis.domain.port.FileWork.Phase;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class SlowFilesTest {
  private static final long SECOND = 1_000_000_000L;
  private static final long BATCH = 800L;
  private static final int TOP = 10;
  private static final int FILES = 12;
  private static final long JUST_BEFORE = 29L;
  private static final long JUST_AFTER = 2L;

  private final AtomicLong now = new AtomicLong();
  private final SlowFiles files = new SlowFiles(now::get, 30 * SECOND);

  @Test
  void keepsTheTenSlowestFilesWithTheirParseAndAnalysisTimes() {
    for (int index = 1; index <= FILES; index++) {
      final long length = index * SECOND;
      files.time("f" + index, Phase.PARSE, "summary", () -> now.addAndGet(length));
      files.time("f" + index, Phase.ANALYSIS, "rule", () -> now.addAndGet(length * 2));
    }

    final List<SlowFiles.FileTime> slowest = files.slowest(TOP);

    assertThat(slowest).hasSize(TOP);
    assertThat(slowest.get(0))
        .isEqualTo(new SlowFiles.FileTime("f12", FILES * SECOND, FILES * 2 * SECOND));
    assertThat(slowest.get(TOP - 1).path()).isEqualTo("f3");
  }

  @Test
  void addsTheTimeOfSeveralRulesOnOneFile() {
    files.time("a", Phase.ANALYSIS, "r1", () -> now.addAndGet(SECOND));
    files.time("a", Phase.ANALYSIS, "r2", () -> now.addAndGet(SECOND));

    assertThat(files.slowest(1).get(0).analysis()).isEqualTo(2 * SECOND);
  }

  @Test
  void namesWorkThatRunsPastTheThresholdOnceWhileItIsStillRunning() {
    final List<SlowFiles.Overdue> seen = new ArrayList<>();
    files.time(
        "big.swift",
        Phase.ANALYSIS,
        "ward:swift/x",
        () -> {
          now.addAndGet(JUST_BEFORE * SECOND);
          seen.addAll(files.overdue());
          now.addAndGet(JUST_AFTER * SECOND);
          seen.addAll(files.overdue());
          seen.addAll(files.overdue());
        }
    );

    assertThat(seen).containsExactly(
        new SlowFiles.Overdue("big.swift", "ward:swift/x", (JUST_BEFORE + JUST_AFTER) * SECOND)
    );
    assertThat(files.overdue()).isEmpty();
  }

  @Test
  void aFailingWorkIsStillTimedAndTheFailureIsKept() {
    assertThatThrownBy(
        () ->
            files.time(
                "a",
                Phase.PARSE,
                "summary",
                () -> {
                  now.addAndGet(SECOND);
                  throw new IllegalStateException("boom");
                }
            )
    ).isInstanceOf(IllegalStateException.class);

    assertThat(files.slowest(1).get(0).parse()).isEqualTo(SECOND);
  }

  @Test
  void timeWaitingForAnotherFileIsNotChargedToTheFile() {
    files.time(
        "tiny.swift",
        Phase.ANALYSIS,
        "rule",
        () -> {
          files.waiting(() -> now.addAndGet(BATCH * SECOND));
          now.addAndGet(SECOND);
        }
    );
    files.time("slow.swift", Phase.ANALYSIS, "rule", () -> now.addAndGet(2 * SECOND));

    final List<SlowFiles.FileTime> slowest = files.slowest(2);

    assertThat(slowest.get(0)).isEqualTo(new SlowFiles.FileTime("slow.swift", 0, 2 * SECOND));
    assertThat(slowest.get(1)).isEqualTo(new SlowFiles.FileTime("tiny.swift", 0, SECOND));
  }

  @Test
  void waitingIsNotCountedAsOverdueWork() {
    final List<SlowFiles.Overdue> seen = new ArrayList<>();
    files.time(
        "a",
        Phase.ANALYSIS,
        "rule",
        () -> {
          files.waiting(() -> now.addAndGet(BATCH * SECOND));
          seen.addAll(files.overdue());
        }
    );

    assertThat(seen).isEmpty();
  }
}
