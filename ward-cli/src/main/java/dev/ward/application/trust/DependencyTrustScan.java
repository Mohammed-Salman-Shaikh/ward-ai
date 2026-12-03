package dev.ward.application.trust;

import dev.ward.application.dependency.DependencyInventoryService;
import dev.ward.domain.config.DependencyTrustOptions;
import dev.ward.domain.dependency.PackageId;
import dev.ward.domain.gate.ProjectFiles;
import dev.ward.domain.project.Project;
import dev.ward.domain.project.ProjectInspection;
import dev.ward.domain.trust.PackageRegistry;
import dev.ward.domain.trust.RegistryUnavailableException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.inject.Inject;

/**
 * Asks the public registries about the resolved packages of a project and of the projects nested
 * under it: a direct dependency the registry does not know, and a resolved version published less
 * than the minimum age ago. Only packages from a registry are asked. A package that cannot be
 * checked (a Git, URL or path dependency, a version the registry gives no date for, a source the
 * registry cannot answer for, a nested project that cannot be resolved) is listed with its reason
 * and never counted as trusted; a name listed as internal is not asked and not listed. Diagnostics
 * name registries and counts, never packages.
 */
public final class DependencyTrustScan {
  private static final Logger LOGGER = Logger.getLogger(DependencyTrustScan.class.getName());
  private final TrustInventory inventory;
  private final PackageChecks checks;

  /** Creates the scan over the inventory, the registries, the files, the clock and discovery. */
  @Inject
  public DependencyTrustScan(
      final DependencyInventoryService inventory,
      final Set<PackageRegistry> registries,
      final ProjectFiles files,
      final Clock clock,
      final ProjectInspection inspection
  ) {
    this.inventory = new TrustInventory(inventory, inspection);
    this.checks = new PackageChecks(registries, files, clock);
  }

  /**
   * Scans {@code project} and the projects nested under it. When {@code offline} is set, or a
   * registry cannot be asked, the result says it could not verify and holds no finding.
   *
   * @throws dev.ward.domain.dependency.DependencyInventoryException if the inventory of {@code
   *     project} cannot be resolved
   */
  public TrustResult scan(
      final Project project,
      final DependencyTrustOptions options,
      final boolean offline
  ) {
    final List<TrustResult.NotChecked> notChecked = new ArrayList<>();
    final List<TrustEntry> candidates =
        candidates(inventory.entries(project, notChecked), options, notChecked);
    if (candidates.isEmpty()) {
      return new TrustResult(List.of(), 0, Map.of(), notChecked, Optional.empty());
    }
    if (offline) {
      return TrustResult.unverified("offline: no registry was asked", notChecked);
    }
    try {
      return TrustRun.of(checks, project, candidates, options, notChecked);
    } catch (RegistryUnavailableException e) {
      LOGGER.log(Level.INFO, "event=dependency-trust outcome=unverified");
      return TrustResult.unverified("could not reach a registry: " + e.getMessage(), notChecked);
    }
  }

  /**
   * The distinct packages to ask about; a package that is also declared counts as declared. The
   * others are listed in {@code notChecked} with their reason.
   */
  private List<TrustEntry> candidates(
      final List<TrustEntry> entries,
      final DependencyTrustOptions options,
      final List<TrustResult.NotChecked> notChecked
  ) {
    final Map<String, TrustEntry> distinct = new LinkedHashMap<>();
    final Map<PackageId, String> skipped = new LinkedHashMap<>();
    for (final TrustEntry entry : entries) {
      final PackageId id = entry.dependency().id();
      final Optional<String> reason = checks.skipReason(entry.dependency());
      if (options.isInternal(id.name())) {
        continue;
      }
      if (reason.isPresent()) {
        skipped.putIfAbsent(id, reason.get());
        continue;
      }
      distinct.merge(
          entry.project().root() + "\n" + id,
          entry,
          (first, second) ->
              second.dependency().direct() && !first.dependency().direct() ? second : first
      );
    }
    skipped.entrySet().stream()
        .map(
            item -> new TrustResult.NotChecked(
                PackageChecks.describe(item.getKey()),
                item.getValue()
            )
        )
        .forEach(notChecked::add);
    return List.copyOf(distinct.values());
  }
}
