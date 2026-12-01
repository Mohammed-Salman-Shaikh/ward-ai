package dev.ward.infrastructure.project.jvm;

import dev.ward.domain.project.Framework;
import java.util.List;
import org.w3c.dom.Document;
import org.w3c.dom.NodeList;

/** The group ids that mark a JVM framework; the first framework whose group matches wins. */
public final class FrameworkGroups {
  private static final List<Group> ALL =
      List.of(
          new Group(Framework.SPRING_BOOT, "org.springframework.boot"),
          new Group(Framework.QUARKUS, "io.quarkus"),
          new Group(Framework.MICRONAUT, "io.micronaut"),
          new Group(Framework.HELIDON, "io.helidon"),
          new Group(Framework.DROPWIZARD, "io.dropwizard"),
          new Group(Framework.JAVALIN, "io.javalin"),
          new Group(Framework.KTOR, "io.ktor")
      );

  private FrameworkGroups() {}

  /** A framework is detected when a POM groupId is its group or one of its sub-groups. */
  public static Framework ofPom(final Document pom) {
    final NodeList groupIds = pom.getElementsByTagName("groupId");
    for (final Group group : ALL) {
      for (int i = 0; i < groupIds.getLength(); i++) {
        final String groupId = groupIds.item(i).getTextContent().trim();
        if (groupId.equals(group.groupId()) || groupId.startsWith(group.groupId() + ".")) {
          return group.framework();
        }
      }
    }
    return Framework.NONE;
  }

  /** A framework is detected when the build script text mentions its group. */
  public static Framework ofScript(final String script) {
    for (final Group group : ALL) {
      if (script.contains(group.groupId())) {
        return group.framework();
      }
    }
    return Framework.NONE;
  }

  private record Group(Framework framework, String groupId) {}
}
