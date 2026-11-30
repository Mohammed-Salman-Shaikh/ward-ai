package dev.ward.analysis.domain.node;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.scope.NameReference;
import dev.ward.analysis.domain.scope.ReferenceAccess;
import dev.ward.analysis.domain.scope.UnitScopes;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Checks that the names of an array-destructuring assignment are recorded as writes. */
class NodeScopeArrayAssignmentTest {
  private static List<String> writesOf(final UnitScopes scopes) {
    return scopes.references().stream()
        .filter(reference -> reference.access() == ReferenceAccess.WRITE)
        .map(NameReference::name)
        .toList();
  }

  @Test
  void everyNameOfAnArrayAssignmentIsWrittenInTypeScriptAndJavaScript() {
    final String body = " { let a = 0, b = 0;\n  [a, b] = g();\n  return a + b; }";
    final List<String> expected = List.of("g", "a", "b", "a", "b");

    assertThat(writesOf(NodeScopeFixtures.javascript("function f(g)" + body)))
        .isEqualTo(expected);
    assertThat(writesOf(NodeScopeFixtures.typescript("function f(g)" + body)))
        .isEqualTo(expected);
    assertThat(
        writesOf(NodeScopeFixtures.typescript("function f(g: () => [number, number])" + body))
    )
        .isEqualTo(expected);
  }

  @Test
  void aRestElementOfAnArrayAssignmentWritesItsName() {
    final String source = "function f(s) { let w = 0; [...[w]] = s; return w; }";

    assertThat(writesOf(NodeScopeFixtures.javascript(source))).containsExactly("s", "w", "w");
    assertThat(writesOf(NodeScopeFixtures.typescript(source))).containsExactly("s", "w", "w");
  }
}
