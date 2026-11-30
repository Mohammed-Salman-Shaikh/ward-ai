package dev.ward.infrastructure.trust;

import dev.ward.domain.trust.RegistryUnavailableException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Map;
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
  private static final int BYTE_MASK = 0xFF;
  private static final int GZIP_FIRST = 0x1F;
  private static final int GZIP_SECOND = 0x8B;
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
  public Optional<String> get(final URI uri) {
    return get(uri, Map.of());
  }

  /**
   * Returns the body at {@code uri} requested with the extra {@code headers}, or empty when the
   * registry answers 404. A header value is never logged.
   *
   * @throws RegistryUnavailableException if the address is not allowed, the registry cannot be
   *     reached or it answers with another status
   */
  public Optional<String> get(final URI uri, final Map<String, String> headers) {
    return send(uri, headers, "GET").map(response -> text(response.body()));
  }

  /**
   * Returns the {@code Last-Modified} time of the file at {@code uri}, asked with a {@code HEAD}
   * request, or empty when the registry answers 404 or sends no such header.
   *
   * @throws RegistryUnavailableException if the address is not allowed, the registry cannot be
   *     reached or it answers with another status
   */
  public Optional<Instant> lastModified(final URI uri) {
    return send(uri, Map.of(), "HEAD")
        .flatMap(response -> response.headers().firstValue("Last-Modified"))
        .flatMap(RegistryHttp::httpDate);
  }

  private static Optional<Instant> httpDate(final String value) {
    try {
      return Optional.of(Instant.from(DateTimeFormatter.RFC_1123_DATE_TIME.parse(value)));
    } catch (DateTimeParseException e) {
      return Optional.empty();
    }
  }

  private Optional<HttpResponse<byte[]>> send(
      final URI uri,
      final Map<String,
      String> headers,
      final String method
  ) {
    final boolean loopback = "http".equals(uri.getScheme()) && "localhost".equals(uri.getHost());
    if (!"https".equals(uri.getScheme()) && !loopback) {
      throw new RegistryUnavailableException("registry metadata is only read over HTTPS");
    }
    final HttpRequest.Builder builder =
        HttpRequest.newBuilder(uri)
            .method(method, HttpRequest.BodyPublishers.noBody())
            .timeout(REQUEST_TIMEOUT)
            .header("User-Agent", clientName)
            .header("Accept", "application/json");
    headers.forEach(builder::header);
    try {
      final HttpResponse<byte[]> response =
          client.send(builder.build(), HttpResponse.BodyHandlers.ofByteArray());
      final int status = response.statusCode();
      LOGGER.log(
          Level.FINE,
          () -> "event=registry-request host=" + uri.getHost() + " status=" + status
      );
      if (status == OK) {
        return Optional.of(response);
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

  /** Decodes a body, unzipping it first when it starts with the gzip magic number. */
  private static String text(final byte[] body) {
    final boolean gzip =
        body.length > 1 && (body[0] & BYTE_MASK) == GZIP_FIRST && (body[1] & BYTE_MASK) == GZIP_SECOND;
    if (!gzip) {
      return new String(body, StandardCharsets.UTF_8);
    }
    try (GZIPInputStream unzipped = new GZIPInputStream(new ByteArrayInputStream(body))) {
      return new String(unzipped.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new RegistryUnavailableException("a registry sent a gzip body that cannot be read", e);
    }
  }
}
