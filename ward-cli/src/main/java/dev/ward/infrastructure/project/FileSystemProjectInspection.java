package dev.ward.infrastructure.project;

import dev.ward.domain.project.BuildTool;
import dev.ward.domain.project.DiscoveredProject;
import dev.ward.domain.project.Framework;
import dev.ward.domain.project.Language;
import dev.ward.domain.project.Project;
import dev.ward.domain.project.ProjectInspection;
import dev.ward.domain.project.TaskRunner;
import dev.ward.infrastructure.project.gradle.GradleAndroidModules;
import dev.ward.infrastructure.project.jvm.JvmSourceLanguages;
import dev.ward.infrastructure.project.node.NodeProjectInspection;
import dev.ward.infrastructure.project.python.PythonProjectInspection;
import dev.ward.infrastructure.project.rust.CargoWorkspaces;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import javax.inject.Inject;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

/** Filesystem-backed project marker scanning and secure Maven metadata inspection. */
public final class FileSystemProjectInspection implements ProjectInspection {
  // Build files are searched this many directories below the repository root.
  public static final int MAX_SEARCH_DEPTH = 4;
  public static final String POM = "pom.xml";
  static final String GIT = ".git";

  /** Framework markers in precedence order; the first framework whose group matches wins. */
  private static final Logger LOGGER =
      Logger.getLogger(FileSystemProjectInspection.class.getName());
  private static final List<FrameworkGroup> FRAMEWORK_GROUPS =
      List.of(
          new FrameworkGroup(Framework.SPRING_BOOT, "org.springframework.boot"),
          new FrameworkGroup(Framework.QUARKUS, "io.quarkus"),
          new FrameworkGroup(Framework.MICRONAUT, "io.micronaut"),
          new FrameworkGroup(Framework.HELIDON, "io.helidon"),
          new FrameworkGroup(Framework.DROPWIZARD, "io.dropwizard"),
          new FrameworkGroup(Framework.JAVALIN, "io.javalin"),
          new FrameworkGroup(Framework.KTOR, "io.ktor")
      );

  private static final List<String> GRADLE_BUILD_FILES =
      List.of("build.gradle", "build.gradle.kts");

  /** Build-file markers in precedence order; the first match decides a directory's project. */
  private static final List<Marker> MARKERS =
      List.of(
          new Marker(POM, FileSystemProjectInspection::mavenProject),
          new Marker("build.gradle.kts", FileSystemProjectInspection::gradleProject),
          new Marker("build.gradle", FileSystemProjectInspection::gradleProject),
          new Marker(NodeProjectInspection.TSCONFIG, NodeProjectInspection::project),
          new Marker(NodeProjectInspection.PACKAGE_JSON, NodeProjectInspection::project),
          new Marker(PythonProjectInspection.PYPROJECT, PythonProjectInspection::project),
          new Marker(PythonProjectInspection.SETUP_PY, PythonProjectInspection::project),
          new Marker(PythonProjectInspection.SETUP_CFG, PythonProjectInspection::project),
          new Marker("go.mod", dir -> new Project(dir, Language.GO, BuildTool.GO, Framework.NONE)),
          new Marker(CargoWorkspaces.MANIFEST, CargoWorkspaces::project)
      );

  /** Creates the stateless adapter that Dagger injects. */
  @Inject
  public FileSystemProjectInspection() {}

  @Override
  public Optional<Project> detect(final Path start) {
    final Path from = start.toAbsolutePath().normalize();
    final Optional<Path> limit = ProjectRoots.searchLimit(from);
    for (Path dir = from; dir != null; dir = ProjectRoots.parentWithin(dir, limit)) {
      final Optional<Project> project = detectedAt(dir);
      if (project.isPresent()) {
        final Project root =
            ProjectRoots.inRepository(ProjectRoots.aggregatorOf(project.get(), limit));
        LOGGER.log(
            Level.INFO,
            () -> "event=project-root start=" + from + " root=" + root.root() + " reason="
                + ProjectRoots.reason(from, root.root(), limit)
        );
        return Optional.of(root);
      }
    }
    return Optional.empty();
  }

  @Override
  public List<DiscoveredProject> discover(final Path start) {
    Path root = start.toAbsolutePath().normalize();
    Path candidate = root;
    Path parent = candidate.getParent();
    while (parent != null && !isRepositoryRoot(candidate)) {
      candidate = parent;
      parent = candidate.getParent();
    }
    if (isRepositoryRoot(candidate)) {
      root = candidate;
    }
    return RepositoryProjectScan.scan(root, MAX_SEARCH_DEPTH).stream()
        .map(
            found ->
                new DiscoveredProject(
                    ProjectRoots.inRepository(found.project()),
                    found.moduleCount()
                )
        )
        .toList();
  }

  private static boolean isRepositoryRoot(final Path dir) {
    return Files.exists(dir.resolve(GIT)) || Files.exists(dir.resolve(POM));
  }

  private static Optional<Project> detectedAt(final Path dir) {
    return projectAt(dir).or(() -> sourcesOnly(dir));
  }

  /**
   * Returns the project of a directory with {@code ward.toml} and no manifest: no build tool, and
   * the languages of the projects below it (Java when it has none).
   */
  private static Optional<Project> sourcesOnly(final Path dir) {
    if (!Files.isRegularFile(dir.resolve(ProjectRoots.WARD_TOML))) {
      return Optional.empty();
    }
    final List<Project> nested =
        RepositoryProjectScan.scan(dir, MAX_SEARCH_DEPTH).stream()
            .map(DiscoveredProject::project)
            .toList();
    final Set<Language> languages =
        nested.stream().flatMap(found -> found.languages().stream()).collect(
            Collectors.toCollection(() -> EnumSet.noneOf(Language.class))
        );
    final Language primary = nested.isEmpty() ? Language.JAVA : nested.getFirst().language();
    return Optional.of(
        new Project(
            dir,
            primary,
            BuildTool.NONE,
            Framework.NONE,
            false,
            dir,
            languages,
            "",
            TaskRunner.NONE,
            null
        )
    );
  }

  /** Returns the project whose marker file is in {@code dir}, if there is one. */
  public static Optional<Project> projectAt(final Path dir) {
    for (final Marker marker : MARKERS) {
      if (Files.isRegularFile(dir.resolve(marker.file()))) {
        return Optional.of(OwnLanguageMembers.ownLanguage(dir, marker.project().apply(dir)));
      }
    }
    try {
      return ListedFileProjects.project(dir);
    } catch (IOException e) {
      // An unreadable directory (for example one behind macOS privacy controls) holds no project.
      LOGGER.log(
          Level.FINE,
          () -> "event=directory-skipped name=" + dir.getFileName() + " error="
              + e.getClass().getSimpleName()
      );
      return Optional.empty();
    }
  }

  private static Project mavenProject(final Path dir) {
    final Optional<Document> pom = parse(dir.resolve(POM));
    final Set<Language> languages = JvmSourceLanguages.of(dir);
    return new Project(
        dir,
        JvmSourceLanguages.primary(languages),
        BuildTool.MAVEN,
        pom.map(FileSystemProjectInspection::framework).orElse(Framework.NONE),
        Files.isRegularFile(dir.resolve("mvnw")),
        dir,
        languages,
        "",
        TaskRunner.NONE,
        null
    );
  }

  private static Project gradleProject(final Path dir) {
    final Set<Language> languages = JvmSourceLanguages.of(dir);
    return new Project(
        dir,
        JvmSourceLanguages.primary(languages),
        BuildTool.GRADLE,
        gradleFramework(dir),
        Files.isExecutable(dir.resolve("gradlew")),
        dir,
        languages,
        "",
        TaskRunner.NONE,
        null
    );
  }

  /** Parses the POM securely; a malformed or hostile POM is still a Maven marker. */
  static Optional<Document> parse(final Path pom) {
    try {
      final DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
      factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
      factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
      factory.setNamespaceAware(false);
      final DocumentBuilder builder = factory.newDocumentBuilder();
      builder.setErrorHandler(null);
      return Optional.of(builder.parse(pom.toFile()));
    } catch (javax.xml.parsers.ParserConfigurationException | SAXException | IOException e) {
      return Optional.empty();
    }
  }

  /** A framework is detected when a POM groupId is its group or one of its sub-groups. */
  private static Framework framework(final Document pom) {
    final NodeList groupIds = pom.getElementsByTagName("groupId");
    for (final FrameworkGroup group : FRAMEWORK_GROUPS) {
      for (int i = 0; i < groupIds.getLength(); i++) {
        final String groupId = groupIds.item(i).getTextContent().trim();
        if (groupId.equals(group.groupId()) || groupId.startsWith(group.groupId() + ".")) {
          return group.framework();
        }
      }
    }
    return Framework.NONE;
  }

  /**
   * A framework is detected when a Gradle build script mentions its plugin or dependency group. The
   * scripts are read as text, so Groovy and Kotlin DSL both match. The Android Gradle Plugin in the
   * root or in a module wins over the groups, since an Android app may depend on a server library.
   */
  private static Framework gradleFramework(final Path dir) {
    final String script =
        GRADLE_BUILD_FILES.stream().map(f -> readText(dir.resolve(f))).reduce("", String::concat);
    if (GradleAndroidModules.appliesAndroid(script) || !GradleAndroidModules.of(dir).isEmpty()) {
      return Framework.ANDROID;
    }
    for (final FrameworkGroup group : FRAMEWORK_GROUPS) {
      if (script.contains(group.groupId())) {
        return group.framework();
      }
    }
    return Framework.NONE;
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

  private record Marker(String file, Function<Path, Project> project) {}

  private record FrameworkGroup(Framework framework, String groupId) {}
}
