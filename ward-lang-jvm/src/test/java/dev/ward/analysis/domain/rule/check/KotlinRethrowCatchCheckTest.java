package dev.ward.analysis.domain.rule.check;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.rule.RuleMatch;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Tests the rethrow-only catch check over parsed Kotlin sources. */
final class KotlinRethrowCatchCheckTest {
  private static final String MESSAGE = "message";
  private static final String LOG = ") { log(x) }";

  @Test
  void reportsALoneRethrowAndOneFollowedByANarrowerOrUnrelatedType() {
    assertThat(run(rethrow("Exception"))).hasSize(1);
    assertThat(run(rethrow("Exception") + " catch (x: CancellationException" + LOG)).hasSize(1);
    assertThat(run(rethrow("CancellationException") + " catch (x: Error" + LOG)).hasSize(1);
  }

  @Test
  void acceptsARethrowFollowedByASupertypeFromTheKnownHierarchy() {
    assertThat(run(rethrow("CancellationException") + " catch (x: Exception" + LOG)).isEmpty();
    assertThat(run(rethrow("CancellationException") + " catch (x: Throwable" + LOG)).isEmpty();
    assertThat(
        run(rethrow("TimeoutCancellationException") + " catch (x: IllegalStateException" + LOG)
    )
        .isEmpty();
    assertThat(run(rethrow("java.io.EOFException") + " catch (x: java.io.IOException" + LOG))
        .isEmpty();
  }

  @Test
  void takesAnUnknownTypeToDeriveFromException() {
    assertThat(run(rethrow("AppFailure") + " catch (x: Exception" + LOG)).isEmpty();
    assertThat(run(rethrow("AppFailure") + " catch (x: RuntimeException" + LOG)).hasSize(1);
  }

  @Test
  void readsTheSuperclassOfAClassDeclaredInTheSameFile() {
    final String classes =
        "open class AppEx(m: String) : RuntimeException(m)\nclass Gone : AppEx(\"g\")\n";
    assertThat(runWith(classes, rethrow("Gone") + " catch (x: AppEx" + LOG)).isEmpty();
    assertThat(runWith(classes, rethrow("Gone") + " catch (x: RuntimeException" + LOG)).isEmpty();
    assertThat(runWith(classes, rethrow("Gone") + " catch (x: IllegalStateException" + LOG))
        .hasSize(1);
  }

  @Test
  void ignoresACatchThatDoesMoreThanRethrowTheCaughtVariable() {
    assertThat(run("try { f() } catch (e: Exception) { throw IllegalStateException(e) }"))
        .isEmpty();
  }

  private static String rethrow(final String type) {
    return "try { f() } catch (e: " + type + ") { throw e }";
  }

  private static List<RuleMatch> run(final String statement) {
    return runWith("", statement);
  }

  private static List<RuleMatch> runWith(final String declarations, final String statement) {
    final String source = declarations + "fun g() {\n" + statement + "\n}\n";
    return new KotlinRethrowCatchCheck(MESSAGE).matches(KotlinTypedCheckFixtures.parse(source));
  }
}
