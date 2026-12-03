package dev.ward.infrastructure.rule;

import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.domain.process.CommandExecutor;
import dev.ward.infrastructure.process.ProcessCommandExecutor;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/** A source tree under a temp folder, and the paths that the source-unit reader finds in it. */
final class SourceTree {
  private static final String SOURCE = "class A {}\n";

  private final Path root;

  SourceTree(final Path root) {
    this.root = root;
  }

  void write(final String path) throws IOException {
    write(path, SOURCE);
  }

  void write(final String path, final String text) throws IOException {
    final Path file = root.resolve(path);
    Files.createDirectories(file.getParent());
    Files.writeString(file, text);
  }

  List<String> paths(final Set<AnalysisLanguage> languages) {
    return paths(new ProcessCommandExecutor(), languages);
  }

  List<String> paths(final CommandExecutor executor, final Set<AnalysisLanguage> languages) {
    return new FileSystemSourceUnits(executor)
        .read(root, languages).stream().map(SourceUnit::path).toList();
  }
}
