package dev.ward.analysis.domain.rule.check;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class KotlinSourceSetsTest {
  @ParameterizedTest
  @ValueSource(
      strings = {
          "src/commonMain/kotlin/A.kt",
          "lib/src/commonTest/kotlin/A.kt",
          "src/nativeMain/kotlin/A.kt",
          "src/jsMain/kotlin/A.kt",
          "src/wasmJsMain/kotlin/A.kt",
          "src\\iosMain\\kotlin\\A.kt"
      }
  )
  void sourceSetsWithoutJavaCannotUseIt(final String path) {
    assertThat(KotlinSourceSets.mayUseJava(path)).isFalse();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
          "src/jvmMain/kotlin/A.kt",
          "src/jvmTest/kotlin/A.kt",
          "src/androidMain/kotlin/A.kt",
          "src/androidUnitTest/kotlin/A.kt",
          "src/desktopMain/kotlin/A.kt",
          "src/main/kotlin/A.kt",
          "src/test/kotlin/A.kt",
          "commonMain/A.kt",
          "A.kt"
      }
  )
  void jvmSourceSetsAndPlainProjectsCanUseIt(final String path) {
    assertThat(KotlinSourceSets.mayUseJava(path)).isTrue();
  }

  @Test
  void anUnknownPathCanUseJava() {
    assertThat(KotlinSourceSets.mayUseJava(null)).isTrue();
  }
}
