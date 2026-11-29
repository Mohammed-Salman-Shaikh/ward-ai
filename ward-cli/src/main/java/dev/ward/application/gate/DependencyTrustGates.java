package dev.ward.application.gate;

import dev.ward.application.trust.DependencyTrustScan;
import dev.ward.application.vulnerability.VulnerabilityRunMode;
import dev.ward.domain.config.DependencyTrustOptions;
import dev.ward.domain.config.GateConfiguration;
import dev.ward.domain.config.WardException;
import dev.ward.domain.gate.QualityGate;
import javax.inject.Inject;

/** Builds the {@code dependency-trust} gate of a configured check. */
public final class DependencyTrustGates {
  private final DependencyTrustScan scan;
  private final VulnerabilityRunMode mode;

  /** Creates the builder over the scan and the run mode that says whether the network is off. */
  @Inject
  public DependencyTrustGates(final DependencyTrustScan scan, final VulnerabilityRunMode mode) {
    this.scan = scan;
    this.mode = mode;
  }

  /**
   * Builds the gate of {@code check} from the optional gate dependencies.
   *
   * @throws WardException if they are unavailable
   */
  static QualityGate from(final GateExtensions extensions, final GateConfiguration check) {
    if (extensions.dependencyTrust() == null) {
      throw new WardException("Dependency trust gate dependencies are unavailable.");
    }
    return extensions.dependencyTrust().create(check);
  }

  /** Creates the gate of {@code check}. */
  QualityGate create(final GateConfiguration check) {
    final DependencyTrustOptions options =
        check.dependencyTrust() == null
            ? DependencyTrustOptions.defaults()
            : check.dependencyTrust();
    return new DependencyTrustGate(check.name(), scan, mode, options);
  }
}
