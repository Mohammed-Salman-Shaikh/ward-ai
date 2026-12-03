package dev.ward.infrastructure.project.maven;

import dev.ward.domain.project.BuildTool;
import dev.ward.domain.project.Framework;
import dev.ward.domain.project.Language;
import dev.ward.domain.project.Project;
import dev.ward.domain.project.TaskRunner;
import dev.ward.infrastructure.project.FileSystemProjectInspection;
import dev.ward.infrastructure.project.jvm.FrameworkGroups;
import dev.ward.infrastructure.project.jvm.JvmSourceLanguages;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Set;
import org.w3c.dom.Document;

/** The Maven project whose {@code pom.xml} is in a directory. */
public final class MavenProjects {
  private MavenProjects() {}

  /** Returns the project of {@code dir}; a malformed POM is still a Maven project. */
  public static Project project(final Path dir) {
    final Optional<Document> pom = FileSystemProjectInspection.parse(dir.resolve("pom.xml"));
    final Set<Language> languages = JvmSourceLanguages.of(dir);
    return new Project(
        dir,
        JvmSourceLanguages.primary(languages),
        BuildTool.MAVEN,
        pom.map(FrameworkGroups::ofPom).orElse(Framework.NONE),
        Files.isRegularFile(dir.resolve("mvnw")),
        dir,
        languages,
        "",
        TaskRunner.NONE,
        null
    );
  }
}
