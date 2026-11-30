package dev.ward.analysis.frontend.antlr;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.format.FormatOptions;
import dev.ward.analysis.domain.format.FormatResult;
import dev.ward.analysis.frontend.antlr.format.ecma.TypeScriptFormatter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** The formatter keeps the JSX of {@code .tsx} units as written. */
class JsxFormatTest {
  private static final Path SYNTAX = Path.of("src/test/resources/syntax");

  @Test
  void formatterKeepsTypeArgumentsOfJsxElements() throws IOException {
    final String text =
        Files.readString(
            SYNTAX.resolve("tsx").resolve("jsx-type-arguments.tsx"),
            StandardCharsets.UTF_8
        );
    final TypeScriptFormatter formatter = new TypeScriptFormatter();

    final FormatResult result = formatter.format(text, FormatOptions.defaults(formatter.options()));

    final String printed =
        result instanceof FormatResult.Formatted formatted ? formatted.text() : text;
    assertThat(result).isNotInstanceOf(FormatResult.Refused.class);
    assertThat(printed)
        .contains("<Picker<\"left\" | \"right\"> value=\"left\" />", "<Picker<string> value");
  }

  @Test
  void formatterKeepsCommentsBetweenJsxAttributes() throws IOException {
    final String text =
        Files.readString(
            SYNTAX.resolve("tsx").resolve("jsx-attribute-comments.tsx"),
            StandardCharsets.UTF_8
        );
    final TypeScriptFormatter formatter = new TypeScriptFormatter();

    final FormatResult result = formatter.format(text, FormatOptions.defaults(formatter.options()));

    final String printed =
        result instanceof FormatResult.Formatted formatted ? formatted.text() : text;
    assertThat(result).isNotInstanceOf(FormatResult.Refused.class);
    assertThat(printed)
        .contains("// the landmark name", "/* keeps the layout */", "// trailing note");
  }

  @Test
  void formatterKeepsJsxTextAndLayoutOfTsx() {
    final String text = "const view = (\n  <div   title = \"a\"   >  hi   there  </div>\n);\n";
    final TypeScriptFormatter formatter = new TypeScriptFormatter();

    final FormatResult result = formatter.format(text, FormatOptions.defaults(formatter.options()));

    final String printed =
        result instanceof FormatResult.Formatted formatted ? formatted.text() : text;
    assertThat(result).isNotInstanceOf(FormatResult.Refused.class);
    assertThat(printed).contains("<div   title = \"a\"   >  hi   there  </div>");
  }
}
