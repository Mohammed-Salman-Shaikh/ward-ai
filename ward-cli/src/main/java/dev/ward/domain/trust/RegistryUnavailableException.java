package dev.ward.domain.trust;

/** A registry could not be asked: no network, a timeout, or an answer that is not understood. */
public final class RegistryUnavailableException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  /** Creates the exception; the message names the registry and never a package. */
  public RegistryUnavailableException(final String message, final Throwable cause) {
    super(message, cause);
  }

  /** Creates the exception; the message names the registry and never a package. */
  public RegistryUnavailableException(final String message) {
    super(message);
  }
}
