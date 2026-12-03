package dev.ward.analysis.application.rule;

import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.port.FileWork;
import dev.ward.analysis.domain.port.TypeFacts;
import java.util.Map;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.Collectors;

/**
 * Wraps the type-fact sources of one run's frontends behind one lock. The sources keep mutable
 * models of the project, so they are asked one unit at a time.
 */
final class LockedTypeSources {
  private LockedTypeSources() {}

  /** Returns the frontends by language, each with a type-fact source that shares one lock. */
  static Map<AnalysisLanguage, FrontendSupport> of(
      final Map<AnalysisLanguage,
      FrontendSupport> support,
      final FileWork fileWork
  ) {
    final Lock typeSources = new ReentrantLock();
    return support.values().stream()
        .collect(
            Collectors.toUnmodifiableMap(
                FrontendSupport::language,
                frontend -> withLockedTypes(frontend, typeSources, fileWork)
            )
        );
  }

  /** Returns {@code frontend} with a type-fact source that answers only while it holds the lock. */
  private static FrontendSupport withLockedTypes(
      final FrontendSupport frontend,
      final Lock lock,
      final FileWork fileWork
  ) {
    return new FrontendSupport(
        frontend.language(),
        frontend.frontend(),
        frontend.capabilities(),
        frontend.lowering(),
        frontend.scopes(),
        frontend.types().map(facts -> locked(facts, lock, fileWork)),
        frontend.manifests(),
        frontend.projectLanguages(),
        frontend.suppression()
    );
  }

  /** Takes {@code lock}, telling {@code fileWork} that the file waits while it is held. */
  static void lockWaiting(final Lock lock, final FileWork fileWork) {
    fileWork.waiting(lock::lock);
  }

  private static TypeFacts locked(final TypeFacts facts, final Lock lock, final FileWork fileWork) {
    return (unit, spans, kinds) -> {
      lockWaiting(lock, fileWork);
      try {
        return facts.factsOf(unit, spans, kinds);
      } finally {
        lock.unlock();
      }
    };
  }
}
