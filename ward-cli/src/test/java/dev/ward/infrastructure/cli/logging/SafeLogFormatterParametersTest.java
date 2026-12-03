package dev.ward.infrastructure.cli.logging;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.logging.Level;
import java.util.logging.LogRecord;
import org.junit.jupiter.api.Test;

class SafeLogFormatterParametersTest {
  @Test
  void fillsTheParametersOfAMessageInsteadOfPrintingThePlaceholder() {
    final LogRecord record = new LogRecord(Level.WARNING, "skipping an extends in {0}");
    record.setLoggerName("dev.ward.x");
    record.setParameters(new Object[] {"tsconfig.json"});

    assertThat(new SafeLogFormatter().format(record))
        .contains("skipping an extends in tsconfig.json")
        .doesNotContain("{0}");
  }

  @Test
  void stillEscapesControlCharactersInTheFilledMessage() {
    final LogRecord record = new LogRecord(Level.FINE, "file {0}");
    record.setParameters(new Object[] {"a\nb"});

    assertThat(new SafeLogFormatter().format(record)).contains("file a\\nb");
  }
}
