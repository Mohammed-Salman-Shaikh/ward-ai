package dev.ward.domain.dependency;

import dev.ward.domain.project.BuildTool;
import java.util.List;
import java.util.Map;

/** Chooses the {@link DependencySource} of a build tool. */
public final class DependencySources {
  private DependencySources() {}

  /**
   * Returns the source of {@code tool} from {@code readers}, the injected sources by build tool. A
   * build tool with no reader (PDM, Hatch, Go, Tuist and XcodeGen) gets a source that
   * fails naming it, never an empty inventory. A sources-only project has no build, so its own
   * inventory is empty; the builds nested below it are read on their own.
   */
  public static DependencySource forBuildTool(
      final BuildTool tool,
      final Map<BuildTool,
      DependencySource> readers
  ) {
    final DependencySource reader = readers.get(tool);
    return switch (tool) {
      case NONE -> project -> new DependencyInventory(List.of());
      case PDM, HATCH, GO, TUIST, XCODEGEN -> new UnsupportedDependencySource(tool);
      default -> reader == null ? new UnsupportedDependencySource(tool) : reader;
    };
  }
}
