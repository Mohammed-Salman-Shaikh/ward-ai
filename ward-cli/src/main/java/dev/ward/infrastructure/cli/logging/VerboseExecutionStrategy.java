package dev.ward.infrastructure.cli.logging;

import java.util.logging.Level;
import java.util.logging.Logger;
import picocli.CommandLine;

/** Picocli execution strategy that owns one logging scope for the complete invocation. */
public final class VerboseExecutionStrategy implements CommandLine.IExecutionStrategy {
  private static final Logger LOGGER = Logger.getLogger(VerboseExecutionStrategy.class.getName());
  private static final String VERBOSE = "--verbose";
  private final CommandLine.IExecutionStrategy delegate;

  /**
   * Wraps {@code delegate} so each invocation logs warnings to stderr, or details with {@code
   * --verbose}.
   */
  public VerboseExecutionStrategy(final CommandLine.IExecutionStrategy delegate) {
    this.delegate = delegate;
  }

  @Override
  public int execute(final CommandLine.ParseResult parseResult) {
    final CommandLine commandLine = parseResult.commandSpec().commandLine();
    final boolean verbose = verbose(parseResult);
    final boolean informational =
        !parseResult.isUsageHelpRequested() && !parseResult.isVersionHelpRequested();
    return LoggingScope.run(
        commandLine.getErr(),
        verbose,
        () -> {
          if (informational) {
            LOGGER.log(Level.INFO, () -> "event=command-start command=" + commandName(parseResult));
          }
          final int result = delegate.execute(parseResult);
          if (informational) {
            LOGGER.log(Level.INFO, () -> "event=command-complete status=completed exit=" + result);
          }
          return result;
        }
    );
  }

  /**
   * The option is inherited by the subcommands, and Picocli records a match on the parse result of
   * the command where it was typed: {@code ward check --verbose} matches on {@code check}, not on
   * the root, so every level of the chain is asked.
   */
  private static boolean verbose(final CommandLine.ParseResult parseResult) {
    return parseResult.hasMatchedOption(VERBOSE)
        || parseResult.subcommands().stream().anyMatch(VerboseExecutionStrategy::verbose);
  }

  private static String commandName(final CommandLine.ParseResult parseResult) {
    return SafeLogFormatter.escape(parseResult.commandSpec().qualifiedName());
  }
}
