package dev.ward.application.trust;

import dev.ward.domain.dependency.Ecosystem;
import dev.ward.domain.dependency.PackageId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * What a trust scan found.
 *
 * @param findings the packages that failed a rule, in report order
 * @param checked the number of distinct packages asked about
 * @param registries how many distinct packages were checked against the registry of each ecosystem
 * @param notChecked the packages and projects that were not checked, each with its reason; a
 *     package listed here is never counted as trusted
 * @param unverified why the scan could not verify anything, or empty when it ran; a scan that could
 *     not verify names no package
 */
public record TrustResult(
    List<Finding> findings,
    int checked,
    Map<Ecosystem,
    Integer> registries,
    List<NotChecked> notChecked,
    Optional<String> unverified
) {
  /** The rule of a direct dependency that its registry does not know. */
  public static final String UNKNOWN_PACKAGE = "ward:deps/unknown-package";

  /** The rule of a resolved version that was published too recently. */
  public static final String MINIMUM_RELEASE_AGE = "ward:deps/minimum-release-age";

  private static final int SAMPLE = 5;

  /** Copies the collections. */
  public TrustResult {
    findings = List.copyOf(findings);
    registries = Map.copyOf(registries);
    notChecked = List.copyOf(notChecked);
  }

  /** The reason of a package that does not come from a registry. */
  public static final String NOT_FROM_REGISTRY =
      "it is not from a registry (a Git, URL, path or snapshot source)";

  /** The reason of a package whose registry gives no publication date for its version. */
  public static final String NO_DATE = "the registry gives no publication date for this version";

  /** The reason of a transitive package that its registry does not know. */
  public static final String UNKNOWN_TRANSITIVE =
      "it is a transitive package not known to the registry";

  /** Groups what was not checked by reason, naming a few of each and counting the rest. */
  public String describeNotChecked() {
    final Map<String, List<String>> byReason = new LinkedHashMap<>();
    notChecked.forEach(
        item -> byReason.computeIfAbsent(item.reason(), key -> new ArrayList<>()).add(
            item.subject()
        )
    );
    return byReason.entrySet().stream()
        .map(
            entry -> entry.getValue().size() + " (" + sample(
                entry.getValue()
            ) + "): " + entry.getKey()
        )
        .collect(Collectors.joining("; "));
  }

  private static String sample(final List<String> subjects) {
    final String shown = subjects.stream().limit(SAMPLE).collect(Collectors.joining(", "));
    return subjects.size() > SAMPLE ? shown + ", and " + (subjects.size() - SAMPLE) + " more" : shown;
  }

  /** Returns a result that verified nothing, for {@code reason}. */
  static TrustResult unverified(final String reason, final List<NotChecked> notChecked) {
    return new TrustResult(List.of(), 0, Map.of(), notChecked, Optional.of(reason));
  }

  /**
   * Something the scan did not check.
   *
   * @param subject a package as {@code <ecosystem> <name> <version>}, or a project
   * @param reason why it was not checked
   */
  public record NotChecked(String subject, String reason) {}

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
