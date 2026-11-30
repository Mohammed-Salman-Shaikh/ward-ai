package dev.ward.analysis.application.rule;

import dev.ward.analysis.domain.ir.AnalysisLanguage;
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
      FrontendSupport> support
  ) {
    final Lock typeSources = new ReentrantLock();
    return support.values().stream()
        .collect(
            Collectors.toUnmodifiableMap(
                FrontendSupport::language,
                frontend -> withLockedTypes(frontend, typeSources)
            )
        );
  }

  /** Returns {@code frontend} with a type-fact source that answers only while it holds the lock. */
  private static FrontendSupport withLockedTypes(final FrontendSupport frontend, final Lock lock) {
    return new FrontendSupport(
        frontend.language(),
        frontend.frontend(),
        frontend.capabilities(),
        frontend.lowering(),
        frontend.scopes(),
        frontend.types().map(facts -> locked(facts, lock)),
        frontend.manifests(),
        frontend.projectLanguages(),
        frontend.suppression()
    );
  }

  private static TypeFacts locked(final TypeFacts facts, final Lock lock) {
    return (unit, spans, kinds) -> {
      lock.lock();
      try {
        return facts.factsOf(unit, spans, kinds);
      } finally {
        lock.unlock();
      }
    };
  }
}
