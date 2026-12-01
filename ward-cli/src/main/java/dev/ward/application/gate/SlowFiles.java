package dev.ward.application.gate;

import dev.ward.analysis.domain.port.FileWork;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Times the work on each file of one run and tells which files are slow: the files with the most
 * time so far, and the work that has run for longer than a threshold and has not ended. It only
 * measures; the work and its result are not changed. Safe for the threads of one run.
 */
public final class SlowFiles implements FileWork {
  private final LongSupplier clock;
  private final long thresholdNanos;
  private final Map<String, Totals> totals = new ConcurrentHashMap<>();
  private final Map<Thread, Flight> flights = new ConcurrentHashMap<>();

  /** Creates the observer that reads time from {@code clock}, in nanoseconds. */
  public SlowFiles(final LongSupplier clock, final long thresholdNanos) {
    this.clock = clock;
    this.thresholdNanos = thresholdNanos;
  }

  /** The time spent on a file, in nanoseconds. */
  record FileTime(String path, long parse, long analysis) {
    long total() {
      return parse + analysis;
    }
  }

  /** A piece of work that has not ended, and how long it has run. */
  record Overdue(String path, String label, long nanos) {}

  private record Flight(String path, String label, long start, AtomicBoolean reported) {}

  private static final class Totals {
    private final LongAdder parse = new LongAdder();
    private final LongAdder analysis = new LongAdder();

    void add(final Phase phase, final long nanos) {
      (phase == Phase.PARSE ? parse : analysis).add(nanos);
    }
  }

  @Override
  public <T> T time(
      final String path,
      final Phase phase,
      final String label,
      final Supplier<T> work
  ) {
    final Thread thread = Thread.currentThread();
    final long start = clock.getAsLong();
    flights.put(thread, new Flight(path, label, start, new AtomicBoolean()));
    try {
      return work.get();
    } finally {
      flights.remove(thread);
      totals.computeIfAbsent(path, key -> new Totals()).add(phase, clock.getAsLong() - start);
    }
  }

  /** Returns the files with the most time, the slowest first, at most {@code limit}. */
  List<FileTime> slowest(final int limit) {
    return totals.entrySet().stream()
        .map(
            entry ->
                new FileTime(
                    entry.getKey(),
                    entry.getValue().parse.sum(),
                    entry.getValue().analysis.sum()
                )
        )
        .sorted(Comparator.comparingLong(FileTime::total).reversed().thenComparing(FileTime::path))
        .limit(limit)
        .toList();
  }

  /** Returns the work that has run past the threshold, each piece once however often asked. */
  List<Overdue> overdue() {
    final long now = clock.getAsLong();
    return flights.values().stream()
        .filter(flight -> now - flight.start() >= thresholdNanos)
        .filter(flight -> flight.reported().compareAndSet(false, true))
        .map(flight -> new Overdue(flight.path(), flight.label(), now - flight.start()))
        .toList();
  }
}
