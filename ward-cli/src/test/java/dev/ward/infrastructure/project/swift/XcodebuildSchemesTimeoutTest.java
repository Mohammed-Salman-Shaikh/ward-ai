package dev.ward.infrastructure.project.swift;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.ward.domain.FakeCommandExecutor;
import dev.ward.domain.config.WardException;
import dev.ward.domain.process.Command;
import dev.ward.domain.process.CommandResult;
import dev.ward.infrastructure.json.ForyJsonCodec;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** {@code xcodebuild -list} is bounded in time and avoids Swift package resolution. */
class XcodebuildSchemesTimeoutTest {
  @TempDir Path root;

  @Test
  void aListThatNeverReturnsFailsWithinTheLimitNamingTheSchemeOption() throws IOException {
    Files.createDirectories(root.resolve("Shop.xcodeproj"));
    final HangingExecutor executor = new HangingExecutor();

    assertThatThrownBy(() -> new XcodebuildSchemes(executor, new ForyJsonCodec()).schemes(root))
        .isInstanceOf(WardException.class)
        .hasMessageContaining("did not finish within " + XcodebuildSchemes.LIST_LIMIT.toSeconds())
        .hasMessageContaining("--scheme");
    assertThat(executor.limits).containsExactly(XcodebuildSchemes.LIST_LIMIT);
  }

  @Test
  void theListDoesNotResolveRemotePackages() throws IOException {
    Files.createDirectories(root.resolve("Shop.xcodeproj"));
    final FakeCommandExecutor executor =
        new FakeCommandExecutor(new CommandResult(0, "{}", "", Duration.ZERO));

    new XcodebuildSchemes(executor, new ForyJsonCodec()).schemes(root);

    assertThat(executor.commands.getFirst())
        .contains("-skipPackageUpdates", "-disableAutomaticPackageResolution");
  }

  /** Reports the timeout that the real executor reports once the limit has passed. */
  private static final class HangingExecutor extends FakeCommandExecutor {
    private final List<Duration> limits = new ArrayList<>();

    HangingExecutor() {
      super(new CommandResult(0, "", "", Duration.ZERO));
    }

    @Override
    public CommandResult execute(final Command command, final Duration limit) {
      limits.add(limit);
      return new CommandResult(-1, "", "Timed out", limit, "PROCESS_TIMEOUT");
    }
  }
}
