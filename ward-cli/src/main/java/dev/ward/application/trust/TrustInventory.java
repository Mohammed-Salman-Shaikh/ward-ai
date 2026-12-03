package dev.ward.application.trust;

import dev.ward.application.dependency.DependencyInventoryService;
import dev.ward.domain.config.WardException;
import dev.ward.domain.project.DiscoveredProject;
import dev.ward.domain.project.Project;
import dev.ward.domain.project.ProjectInspection;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Reads the resolved packages of a project and of the projects nested under it. */
final class TrustInventory {
  private static final Logger LOGGER = Logger.getLogger(TrustInventory.class.getName());
  private final DependencyInventoryService inventory;
  private final ProjectInspection inspection;

  TrustInventory(final DependencyInventoryService inventory, final ProjectInspection inspection) {
    this.inventory = inventory;
    this.inspection = inspection;
  }

  /**
   * The resolved packages of {@code project} and of every project nested under it. A nested
   * project that cannot be resolved is listed as not checked; the root project must resolve.
   */
  List<TrustEntry> entries(final Project project, final List<TrustResult.NotChecked> notChecked) {
    final List<TrustEntry> entries = new ArrayList<>(read(project));
    for (final Project nested : nested(project)) {
      try {
        entries.addAll(read(nested));
      } catch (WardException e) {
        LOGGER.log(Level.INFO, "event=dependency-trust nested=unresolved");
        notChecked.add(
            new TrustResult.NotChecked(
                "project " + project.root().relativize(nested.root()),
                "its dependencies could not be read: " + e.getMessage()
            )
        );
      }
    }
    return entries;
  }

  private List<TrustEntry> read(final Project project) {
    return inventory.inventory(project).modules().stream()
        .flatMap(module -> module.dependencies().stream())
        .map(dependency -> new TrustEntry(project, dependency))
        .toList();
  }

  private List<Project> nested(final Project project) {
    return inspection.discover(project.root()).stream()
        .map(DiscoveredProject::project)
        .filter(found -> !found.root().equals(project.root()))
        .filter(found -> found.root().startsWith(project.root()))
        .toList();
  }
}
