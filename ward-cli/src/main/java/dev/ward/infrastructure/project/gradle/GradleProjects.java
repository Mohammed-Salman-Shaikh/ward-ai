package dev.ward.infrastructure.project.gradle;

import dev.ward.domain.project.BuildTool;
import dev.ward.domain.project.Framework;
import dev.ward.domain.project.Language;
import dev.ward.domain.project.Project;
import dev.ward.domain.project.TaskRunner;
import dev.ward.infrastructure.project.jvm.FrameworkGroups;
import dev.ward.infrastructure.project.jvm.JvmSourceLanguages;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/** The Gradle project whose build script is in a directory. */
public final class GradleProjects {
  private static final List<String> GRADLE_BUILD_FILES =
      List.of("build.gradle", "build.gradle.kts");

  private GradleProjects() {}

  /** Returns the Gradle project of {@code dir}. */
  public static Project project(final Path dir) {
    final Set<Language> languages = JvmSourceLanguages.of(dir);
    return new Project(
        dir,
        JvmSourceLanguages.primary(languages),
        BuildTool.GRADLE,
        framework(dir),
        Files.isExecutable(dir.resolve("gradlew")),
        dir,
        languages,
        "",
        TaskRunner.NONE,
        null
    );
  }

  /**
   * A framework is detected when a Gradle build script mentions its plugin or dependency group. The
   * scripts are read as text, so Groovy and Kotlin DSL both match. The Android Gradle Plugin in the
   * root or in a module wins over the groups, since an Android app may depend on a server library.
   */
  private static Framework framework(final Path dir) {
    final String script =
        GRADLE_BUILD_FILES.stream().map(f -> readText(dir.resolve(f))).reduce("", String::concat);
    if (GradleAndroidModules.appliesAndroid(script) || !GradleAndroidModules.of(dir).isEmpty()) {
      return Framework.ANDROID;
    }
    return FrameworkGroups.ofScript(script);
  }

  /** Returns the file's text, or an empty string when the file is missing or unreadable. */
  private static String readText(final Path file) {
    if (!Files.isRegularFile(file)) {
      return "";
    }
    try {
      return Files.readString(file);
    } catch (IOException e) {
      return "";
    }
  }
}
