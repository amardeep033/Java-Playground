package com.eventrelay.servicea.delivery.client;

import com.eventrelay.completions.v1.Completion;
import com.eventrelay.completions.v1.CompletionFeedGrpc;
import com.eventrelay.completions.v1.CompletionRequest;
import com.eventrelay.servicea.auth.InternalServiceToken;
import com.eventrelay.servicea.delivery.messaging.DeliveryStatusMessage;
import io.grpc.ManagedChannel;
import io.grpc.Metadata;
import io.grpc.netty.shaded.io.grpc.netty.GrpcSslContexts;
import io.grpc.netty.shaded.io.grpc.netty.NettyChannelBuilder;
import io.grpc.stub.MetadataUtils;
import jakarta.annotation.PreDestroy;
import java.io.File;
import java.net.InetAddress;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class DeliveryCompletionClient {
    private static final Metadata.Key<String> AUTHORIZATION = Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER);
    private final ManagedChannel channel;
    private final CompletionFeedGrpc.CompletionFeedBlockingStub stub;
    private final long deadlineMs;

    public DeliveryCompletionClient(InternalServiceToken token,
            @Value("${app.reconciliation.grpc.host:127.0.0.1}") String host,
            @Value("${app.reconciliation.grpc.port:9092}") int port,
            @Value("${app.reconciliation.grpc.deadline-ms:10000}") long deadlineMs,
            @Value("${app.reconciliation.grpc.tls.enabled:false}") boolean tls,
            @Value("${app.reconciliation.grpc.tls.trust-certificate:}") String trustCertificate) throws Exception {
        if (deadlineMs < 1) throw new IllegalArgumentException("Invalid reconciliation gRPC deadline");
        if (!tls && !InetAddress.getByName(host).isLoopbackAddress())
            throw new IllegalArgumentException("gRPC TLS is required for a non-loopback service address");
        var builder = NettyChannelBuilder.forAddress(host, port).maxInboundMessageSize(8 * 1024 * 1024);
        if (tls) {
            var ssl = GrpcSslContexts.forClient();
            if (!trustCertificate.isBlank()) ssl.trustManager(new File(trustCertificate));
            builder.sslContext(ssl.build());
        } else builder.usePlaintext();
        this.channel = builder.build();
        var metadata = new Metadata();
        metadata.put(AUTHORIZATION, "Bearer " + token.value());
        this.stub = CompletionFeedGrpc.newBlockingStub(channel).withInterceptors(MetadataUtils.newAttachHeadersInterceptor(metadata));
        this.deadlineMs = deadlineMs;
    }

    // gRPC call to service B with the cursor and page size.
    public List<DeliveryStatusMessage> fetch(Instant after, UUID after_delivery_id, int size) {
        var request = CompletionRequest.newBuilder().setAfter(after.toString()).setAfterId(after_delivery_id.toString()).setSize(size).build();
        var page = stub.withDeadlineAfter(deadlineMs, TimeUnit.MILLISECONDS).listCompletions(request);
        if (page.getItemsCount() > size) throw new IllegalStateException("Invalid completion feed");
        return page.getItemsList().stream().map(this::fromProto).toList();
    }

    private DeliveryStatusMessage fromProto(Completion message) {
        var attempts = message.getAttemptsList().stream().map(a -> new DeliveryStatusMessage.Attempt(
                a.getAttemptNumber(), a.hasHttpStatus() ? a.getHttpStatus() : null, a.hasError() ? a.getError() : null,
                Instant.parse(a.getStartedAt()), Instant.parse(a.getCompletedAt()),
                a.hasResponseBody() ? a.getResponseBody() : null, a.hasContentType() ? a.getContentType() : null,
                a.getResponseTruncated())).toList();
        return new DeliveryStatusMessage(message.getSchemaVersion(), UUID.fromString(message.getMessageId()),
                UUID.fromString(message.getDeliveryId()), UUID.fromString(message.getEventId()),
                UUID.fromString(message.getApplicationId()), UUID.fromString(message.getEndpointId()), message.getStatus(),
                message.getAttemptCount(), message.getSequence(), message.hasHttpStatus() ? message.getHttpStatus() : null,
                message.hasError() ? message.getError() : null,
                message.hasNextAttemptAt() ? Instant.parse(message.getNextAttemptAt()) : null,
                Instant.parse(message.getUpdatedAt()), attempts);
    }

    @PreDestroy
    public void close() { channel.shutdown(); }
}

// The authenticated gRPC request carries the same cursor, page size and completion fields.
// Example completion payload (shown in JSON form for readability):
// {
//   "items": [
//     {
//       "schemaVersion": 2,
//       "messageId": "66666666-6666-4666-8666-666666666666",
//       "deliveryId": "77777777-7777-4777-8777-777777777777",
//       "eventId": "33333333-3333-4333-8333-333333333333",
//       "applicationId": "44444444-4444-4444-8444-444444444444",
//       "endpointId": "55555555-5555-4555-8555-555555555555",
//       "status": DomainValues.SUCCEEDED,
//       "attemptCount": 1,
//       "sequence": 1,
//       "httpStatus": 200,
//       "error": null,
//       "nextAttemptAt": null,
//       "updatedAt": "2026-11-23T10:00:05Z",
//       "attempts": [
//         {
//           "attemptNumber": 1,
//           "httpStatus": 200,
//           "error": null,
//           "startedAt": "2026-11-23T10:00:04Z",
//           "completedAt": "2026-11-23T10:00:05Z",
//           "responseBody": "{\"received\":true}",
//           "contentType": "application/json",
//           "responseTruncated": false
//         }
//       ]
//     }
//   ]
// }