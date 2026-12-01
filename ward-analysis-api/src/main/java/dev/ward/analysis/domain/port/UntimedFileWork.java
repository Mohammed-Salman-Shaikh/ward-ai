package dev.ward.analysis.domain.port;

import java.util.function.Supplier;

/** The {@link FileWork} that runs the work and observes nothing; get it from {@code none()}. */
public final class UntimedFileWork implements FileWork {
  @Override
  public <T> T time(
      final String path,
      final Phase phase,
      final String label,
      final Supplier<T> work
  ) {
    return work.get();
  }
}
