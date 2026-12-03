package dev.ward.analysis.domain.python;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.port.ProjectContext;
import dev.ward.analysis.frontend.antlr.AntlrLanguageFrontend;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** Which files of a project a scan reads, and that it reads each of them once. */
class PythonProjectFilesTest {
  private static final String MATCHING = "pkg/a.py";

  private static PythonProjectFiles files(final SourceUnit... units) {
    return new PythonProjectFiles(
        new ProjectContext(List.of(units), Map.of(), new AntlrLanguageFrontend())
    );
  }

  private static SourceUnit python(final String path, final String text) {
    return new SourceUnit(path, AnalysisLanguage.PYTHON, text);
  }

  @Test
  void readsOnlyThePythonFilesWhoseTextMatches() {
    final PythonProjectFiles files =
        files(
            python(MATCHING, "def target():\n    pass\n"),
            python("pkg/b.py", "def other():\n    pass\n"),
            new SourceUnit("pkg/c.ts", AnalysisLanguage.TYPESCRIPT, "target")
        );

    files.read(Pattern.compile("target"));

    assertThat(files.count()).isEqualTo(1);
    assertThat(files.files()).hasSize(1);
  }

  @Test
  void readsAFileOnlyOnceAndSkipsOneThatDoesNotParse() {
    final PythonProjectFiles files =
        files(python(MATCHING, "x = 1\n"), python("pkg/bad.py", "def (:\n"));

    files.read(Pattern.compile("."));
    files.read(Pattern.compile("."));

    assertThat(files.count()).isEqualTo(1);
  }

  @Test
  void importingMatchesNothingForNoNames() {
    assertThat(Pattern.compile(PythonProjectFiles.importing(List.of())).matcher("import a").find())
        .isFalse();
    assertThat(
        Pattern.compile(PythonProjectFiles.importing(List.of("pkg.fail")))
            .matcher("from pkg import fail")
            .find()
    ).isTrue();
  }
}
