package com.eventrelay.servicea.delivery.client;

import com.eventrelay.completions.v1.Attempt;
import com.eventrelay.completions.v1.Completion;
import com.eventrelay.completions.v1.CompletionFeedGrpc;
import com.eventrelay.completions.v1.CompletionPage;
import com.eventrelay.completions.v1.CompletionRequest;
import com.eventrelay.servicea.auth.InternalServiceToken;
import io.grpc.ServerBuilder;
import io.grpc.ServerInterceptors;
import io.grpc.Metadata;
import io.grpc.Context;
import java.util.concurrent.atomic.AtomicReference;
import io.grpc.stub.StreamObserver;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named = "RELAY_GRPC_TEST", matches = "true")
class DeliveryCompletionClientGrpcTest {
    @Test void refusesRemotePlaintextConnection() {
        assertThrows(IllegalArgumentException.class, () -> new DeliveryCompletionClient(
                mock(InternalServiceToken.class), "192.0.2.1", 9092, 1000, false, ""));
    }

    @Test void mapsCompletePageAndOptionalFields() throws Exception {
        UUID id = UUID.randomUUID();
        var authorization = new AtomicReference<String>();
        var deadlinePresent = new java.util.concurrent.atomic.AtomicBoolean();
        var implementation = new CompletionFeedGrpc.CompletionFeedImplBase() {
            @Override public void listCompletions(CompletionRequest request, StreamObserver<CompletionPage> observer) {
                deadlinePresent.set(Context.current().getDeadline() != null);
                var attempt = Attempt.newBuilder().setAttemptNumber(1).setHttpStatus(200)
                        .setStartedAt(Instant.EPOCH.toString()).setCompletedAt(Instant.EPOCH.toString())
                        .setResponseBody("").setResponseTruncated(true).build();
                var item = Completion.newBuilder().setSchemaVersion(2).setMessageId(id.toString())
                        .setDeliveryId(id.toString()).setEventId(id.toString()).setApplicationId(id.toString())
                        .setEndpointId(id.toString()).setStatus("SUCCEEDED").setAttemptCount(1).setSequence(1)
                        .setHttpStatus(200).setUpdatedAt(Instant.EPOCH.toString()).addAttempts(attempt).build();
                observer.onNext(CompletionPage.newBuilder().addItems(item).build());
                observer.onCompleted();
            }
        };
        var interceptor = new io.grpc.ServerInterceptor() {
            @Override public <ReqT, RespT> io.grpc.ServerCall.Listener<ReqT> interceptCall(
                    io.grpc.ServerCall<ReqT, RespT> call, Metadata headers, io.grpc.ServerCallHandler<ReqT, RespT> next) {
                authorization.set(headers.get(Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER)));
                return next.startCall(call, headers);
            }
        };
        var server = ServerBuilder.forPort(0).addService(ServerInterceptors.intercept(implementation, interceptor)).build().start();
        var token = mock(InternalServiceToken.class);
        when(token.value()).thenReturn("valid");
        var client = new DeliveryCompletionClient(token, "127.0.0.1", server.getPort(), 10000, false, "");
        try {
            var item = client.fetch(Instant.EPOCH, id, 1).getFirst();
            item.validate();
            assertEquals(id, item.deliveryId());
            assertEquals("Bearer valid", authorization.get());
            assertTrue(deadlinePresent.get());
            assertNull(item.error());
            assertNull(item.nextAttemptAt());
            assertEquals("", item.attempts().getFirst().responseBody());
            assertTrue(item.attempts().getFirst().responseTruncated());
            assertNull(item.attempts().getFirst().contentType());
        } finally { client.close(); server.shutdownNow(); }
    }
}
