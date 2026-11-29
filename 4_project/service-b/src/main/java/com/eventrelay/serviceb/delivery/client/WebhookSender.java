package com.eventrelay.serviceb.delivery.client;

import com.eventrelay.serviceb.common.HttpHeaderNames;
import org.springframework.http.HttpHeaders;
import com.eventrelay.serviceb.common.crypto.SigningSecrets;
import com.eventrelay.serviceb.delivery.dto.WebhookResult;
import com.eventrelay.serviceb.delivery.messaging.DeliveryCommand;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.Arrays;
import java.util.concurrent.*;
import org.springframework.stereotype.Component;

@Component
public class WebhookSender {

    // virtual thread are like rust tokio spawn - 1 platform thread with n virtual threads
    private final ExecutorService previews = Executors.newVirtualThreadPerTaskExecutor();
    private final SigningSecrets secrets;
    private final HttpClient client = HttpClient.newBuilder()
                                        .connectTimeout(Duration.ofSeconds(5))
                                        .followRedirects(HttpClient.Redirect.NEVER)
                                        .build();

    // get the master key
    public WebhookSender(SigningSecrets secrets) {
        this.secrets = secrets;
    }

    // ------------------------------------------------

    public WebhookResult send(DeliveryCommand command, int attempt) throws InterruptedException {
        Instant started = Instant.now();
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(command.timeoutMs());
        long timestamp = started.getEpochSecond();
        String signature;
        try {
            // get the original signing key secret + sign 
            signature = secrets.signature(command.signingSecretEncrypted(), command.endpointId(), command.deliveryId(), timestamp, command.body());
        } catch (IllegalStateException ex) {
            return new WebhookResult(
                    null, "Signing secret unavailable", false, started, Instant.now());
        }


        try {
            var request =
                    HttpRequest.newBuilder(URI.create(command.url()))
                            .timeout(Duration.ofMillis(command.timeoutMs()))
                            .header(HttpHeaders.CONTENT_TYPE, "application/json")
                            .header(HttpHeaders.USER_AGENT, "EventRelay/0.1")
                            .header(HttpHeaderNames.WEBHOOK_ID, command.deliveryId().toString())
                            .header(HttpHeaderNames.WEBHOOK_TIMESTAMP, Long.toString(timestamp))
                            // sends signature in header -- for auth and integrity
                            .header(HttpHeaderNames.WEBHOOK_SIGNATURE, signature)
                            .header(HttpHeaderNames.IDEMPOTENCY_KEY, command.deliveryId().toString())
                            .header(HttpHeaderNames.EVENT_ID, command.eventId().toString())
                            .header(HttpHeaderNames.EVENT_TYPE, command.eventType())
                            .header(HttpHeaderNames.ATTEMPT, Integer.toString(attempt))
                            // and original non encrypted body
                            .POST(HttpRequest.BodyPublishers.ofString(command.body(), StandardCharsets.UTF_8))
                            .build();
            
            var response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (var stream = response.body()) {
                int code = response.statusCode();
                String contentType = response.headers().firstValue(HttpHeaders.CONTENT_TYPE).orElse("");
                contentType = contentType.substring(0, Math.min(256, contentType.length()));
                String preview = null;
                boolean truncated = false;
                if (contentType.isEmpty()
                        || contentType.startsWith("text/")
                        || contentType.contains("json")
                        || contentType.contains("xml")) {
                    Future<byte[]> reading = previews.submit(() -> stream.readNBytes(4097));
                    try {
                        byte[] bytes =
                                reading.get(
                                        Math.max(1, deadline - System.nanoTime()),
                                        TimeUnit.NANOSECONDS);
                        truncated = bytes.length > 4096;
                        preview =
                                new String(
                                        Arrays.copyOf(bytes, Math.min(4096, bytes.length)),
                                        StandardCharsets.UTF_8);
                    } catch (TimeoutException ex) {
                        reading.cancel(true);
                        return new WebhookResult(
                                code,
                                "Response read timed out",
                                true,
                                started,
                                Instant.now(),
                                null,
                                contentType,
                                false);
                    } catch (ExecutionException ex) {
                        return new WebhookResult(
                                code,
                                "Response read failed",
                                true,
                                started,
                                Instant.now(),
                                null,
                                contentType,
                                false);
                    } finally {
                        if (!reading.isDone()) reading.cancel(true);
                    }
                }
                return new WebhookResult(
                        code,
                        code >= 200 && code < 300 ? null : "HTTP " + code,
                        retryable(code),
                        started,
                        Instant.now(),
                        preview,
                        contentType,
                        truncated);
            }
        } catch (IOException ex) {
            return new WebhookResult(
                    null, ex.getClass().getSimpleName(), true, started, Instant.now());
        } catch (IllegalArgumentException ex) {
            return new WebhookResult(
                    null, "Invalid destination request", false, started, Instant.now());
        }
    }

    public static boolean retryable(int status) {
        return status == 408 || status == 425 || status == 429 || status >= 500;
    }

    @PreDestroy
    public void close() {
        previews.close();
    }
}

// 1. each endpoint has own signing secret generated and kept by client
// 2. service a encrypts that signing secret using master key and then sends to service b 
// 3. service b decrypts and gets the signing secret using same master key 
// 4. now we send the original content in body + signature(signing secret + content) in header
// 5. client already has the signing secret and they also try to generate signature with content recieved in body
// 6. matching signature authenticates and checks the integrity of the msg recieved
// Note: our API key just authenticates
