package dev.ward.application.trust;

import dev.ward.domain.dependency.Ecosystem;
import dev.ward.domain.dependency.PackageId;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * What a trust scan found.
 *
 * @param findings the packages that failed a rule, in report order
 * @param checked the number of distinct packages asked about
 * @param registries the ecosystems whose registry was asked, in ecosystem order
 * @param notChecked the ecosystems of the project that have no registry adapter yet
 * @param unverified why the scan could not verify anything, or empty when it ran; a scan that could
 *     not verify names no package
 */
public record TrustResult(
    List<Finding> findings,
    int checked,
    Set<Ecosystem> registries,
    Set<Ecosystem> notChecked,
    Optional<String> unverified
) {
  /** The rule of a direct dependency that its registry does not know. */
  public static final String UNKNOWN_PACKAGE = "ward:deps/unknown-package";

  /** The rule of a resolved version that was published too recently. */
  public static final String MINIMUM_RELEASE_AGE = "ward:deps/minimum-release-age";

  /** Copies the collections. */
  public TrustResult {
    findings = List.copyOf(findings);
    registries = Set.copyOf(registries);
    notChecked = Set.copyOf(notChecked);
  }

  /** Returns a result that verified nothing, for {@code reason}. */
  static TrustResult unverified(final String reason, final Set<Ecosystem> notChecked) {
    return new TrustResult(List.of(), 0, Set.of(), notChecked, Optional.of(reason));
  }

  /**
   * One violation.
   *
   * @param ruleId {@link #UNKNOWN_PACKAGE} or {@link #MINIMUM_RELEASE_AGE}
   * @param pkg the package and version
   * @param file the project-relative file that declares it
   * @param line the 1-based line of the declaration, or {@code null} when it was not found
   * @param message what is wrong, naming the publication date for the age rule
   */
  public record Finding(String ruleId, PackageId pkg, String file, Integer line, String message) {}
}
