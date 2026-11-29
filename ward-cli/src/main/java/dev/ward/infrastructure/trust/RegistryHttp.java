package dev.ward.infrastructure.trust;

import dev.ward.domain.trust.RegistryUnavailableException;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Reads one registry document over HTTP. Only HTTPS is accepted unless the address is a loopback
 * one, which tests use. A request carries the package name in its path and the client name, and
 * nothing else. Diagnostics name the host and the status, never the path or the body.
 */
public final class RegistryHttp {
  private static final Logger LOGGER = Logger.getLogger(RegistryHttp.class.getName());
  private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
  private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);
  private static final int OK = 200;
  private static final int NOT_FOUND = 404;
  private final String clientName;
  private final HttpClient client =
      HttpClient.newBuilder()
          .followRedirects(HttpClient.Redirect.NORMAL)
          .connectTimeout(CONNECT_TIMEOUT)
          .build();

  /** Creates the reader; {@code wardVersion} names the client. */
  public RegistryHttp(final String wardVersion) {
    this.clientName = "ward/" + wardVersion;
  }

  /**
   * Returns the body at {@code uri}, or empty when the registry answers 404.
   *
   * @throws RegistryUnavailableException if the address is not allowed, the registry cannot be
   *     reached or it answers with another status
   */
  Optional<String> get(final URI uri) {
    final boolean loopback = "http".equals(uri.getScheme()) && "localhost".equals(uri.getHost());
    if (!"https".equals(uri.getScheme()) && !loopback) {
      throw new RegistryUnavailableException("registry metadata is only read over HTTPS");
    }
    final HttpRequest request =
        HttpRequest.newBuilder(uri)
            .timeout(REQUEST_TIMEOUT)
            .header("User-Agent", clientName)
            .header("Accept", "application/json")
            .build();
    try {
      final HttpResponse<String> response =
          client.send(request, HttpResponse.BodyHandlers.ofString());
      final int status = response.statusCode();
      LOGGER.log(
          Level.FINE,
          () -> "event=registry-request host=" + uri.getHost() + " status=" + status
      );
      if (status == OK) {
        return Optional.of(response.body());
      }
      if (status == NOT_FOUND) {
        return Optional.empty();
      }
      throw new RegistryUnavailableException(uri.getHost() + " answered status " + status);
    } catch (IOException e) {
      throw new RegistryUnavailableException(uri.getHost() + " cannot be reached", e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new RegistryUnavailableException(
          "the request to " + uri.getHost() + " was interrupted",
          e
      );
    }
  }
}
