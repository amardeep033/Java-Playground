package com.eventrelay.serviceb.delivery.client;

import com.eventrelay.serviceb.common.HttpHeaderNames;
import com.eventrelay.serviceb.common.crypto.SigningSecrets;
import com.eventrelay.serviceb.delivery.dto.WebhookResult;
import com.eventrelay.serviceb.delivery.messaging.DeliveryCommand;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;

@Component
public class WebhookSender implements AutoCloseable {
    // virtual threads are like rust tokio spawn - many virtual threads share platform threads
    private final ExecutorService requests = Executors.newVirtualThreadPerTaskExecutor();
    private final SigningSecrets secrets;
    private final PublicDestinationResolver resolver;
    private final CloseableHttpClient client;

    // get the master key through the signing service
    @Autowired
    public WebhookSender(SigningSecrets secrets, @Value("${app.webhook.allow-loopback:false}") boolean allowLoopback) {
        this(secrets, new PublicDestinationResolver(allowLoopback));
    }

    WebhookSender(SigningSecrets secrets, PublicDestinationResolver resolver) {
        this.secrets = secrets;
        this.resolver = resolver;
        var manager = PoolingHttpClientConnectionManagerBuilder.create().setDnsResolver(resolver).build();
        this.client = HttpClients.custom().setConnectionManager(manager)
                .setConnectionReuseStrategy((request, response, context) -> false)
                .disableRedirectHandling().disableAutomaticRetries().disableCookieManagement()
                .disableContentCompression().build();
    }

    // ------------------------------------------------
    public WebhookResult send(DeliveryCommand command, int attempt) throws InterruptedException {
        Instant started = Instant.now();
        URI uri;
        try {
            uri = URI.create(command.url());
            resolver.validateLiteral(uri);
        } catch (IllegalArgumentException | PublicDestinationResolver.BlockedDestinationException ex) {
            return new WebhookResult(null, "Webhook destination is not allowed", false, started, Instant.now());
        } catch (IOException ex) {
            return new WebhookResult(null, "Destination resolution failed", true, started, Instant.now());
        }
        String signature;
        try {
            // get the original signing key secret + sign
            signature = secrets.signature(command.signingSecretEncrypted(), command.endpointId(), command.deliveryId(), started.getEpochSecond(), command.body());
        } catch (IllegalStateException ex) {
            return new WebhookResult(null, "Signing secret unavailable", false, started, Instant.now());
        }
        var request = new HttpPost(uri);
        request.setConfig(RequestConfig.custom()
                .setConnectTimeout(Math.min(5000, command.timeoutMs()), TimeUnit.MILLISECONDS)
                .setConnectionRequestTimeout(command.timeoutMs(), TimeUnit.MILLISECONDS)
                .setResponseTimeout(command.timeoutMs(), TimeUnit.MILLISECONDS).build());
        request.setHeader(HttpHeaders.USER_AGENT, "EventRelay/0.1");
        request.setHeader(HttpHeaderNames.WEBHOOK_ID, command.deliveryId().toString());
        request.setHeader(HttpHeaderNames.WEBHOOK_TIMESTAMP, Long.toString(started.getEpochSecond()));
        // sends signature in header -- for auth and integrity
        request.setHeader(HttpHeaderNames.WEBHOOK_SIGNATURE, signature);
        request.setHeader(HttpHeaderNames.IDEMPOTENCY_KEY, command.deliveryId().toString());
        request.setHeader(HttpHeaderNames.EVENT_ID, command.eventId().toString());
        request.setHeader(HttpHeaderNames.EVENT_TYPE, command.eventType());
        request.setHeader(HttpHeaderNames.ATTEMPT, Integer.toString(attempt));
        // and original non encrypted body
        request.setEntity(new StringEntity(command.body(), ContentType.APPLICATION_JSON));
        var responseStatus = new AtomicReference<Integer>();
        var responseType = new AtomicReference<String>();
        Future<WebhookResult> future = requests.submit(() -> {
            try (var response = client.executeOpen(null, request, null)) {
                int code = response.getCode();
                responseStatus.set(code);
                var header = response.getFirstHeader(HttpHeaders.CONTENT_TYPE);
                String contentType = header == null ? "" : header.getValue();
                contentType = contentType.substring(0, Math.min(256, contentType.length()));
                responseType.set(contentType);
                String preview = null;
                boolean truncated = false;
                var entity = response.getEntity();
                if (entity != null && (contentType.isEmpty() || contentType.startsWith("text/")
                        || contentType.contains("json") || contentType.contains("xml"))) {
                    byte[] bytes = entity.getContent().readNBytes(4097);
                    truncated = bytes.length > 4096;
                    preview = new String(Arrays.copyOf(bytes, Math.min(4096, bytes.length)), StandardCharsets.UTF_8);
                }
                return new WebhookResult(code, code >= 200 && code < 300 ? null : "HTTP " + code,
                        retryable(code), started, Instant.now(), preview, contentType, truncated);
            }
        });
        try {
            return future.get(command.timeoutMs(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException ex) {
            request.cancel();
            future.cancel(true);
            return new WebhookResult(responseStatus.get(), responseStatus.get() == null ? "Request timed out" : "Response read timed out",
                    true, started, Instant.now(), null, responseType.get(), false, true);
        } catch (ExecutionException ex) {
            Throwable cause = ex.getCause();
            while (cause != null) {
                if (cause instanceof PublicDestinationResolver.BlockedDestinationException)
                    return new WebhookResult(null, "Webhook destination is not allowed", false, started, Instant.now());
                cause = cause.getCause();
            }
            if (responseStatus.get() != null)
                return new WebhookResult(responseStatus.get(), "Response read failed", true, started,
                        Instant.now(), null, responseType.get(), false);
            return new WebhookResult(null, "Webhook request failed", true, started, Instant.now());
        } catch (InterruptedException ex) {
            request.cancel();
            future.cancel(true);
            throw ex;
        }
    }

    public static boolean retryable(int status) {
        return status == 408 || status == 425 || status == 429 || status >= 500;
    }

    @PreDestroy
    @Override
    public void close() throws IOException {
        client.close();
        requests.close();
    }
}

// 1. each endpoint has own signing secret generated and kept by client
// 2. service a encrypts that signing secret using master key and then sends to service b
// 3. service b decrypts and gets the signing secret using same master key
// 4. now we send the original content in body + signature(signing secret + content) in header
// 5. client already has the signing secret and they also try to generate signature with content recieved in body
// 6. matching signature authenticates and checks the integrity of the msg recieved
// Note: our API key just authenticates
