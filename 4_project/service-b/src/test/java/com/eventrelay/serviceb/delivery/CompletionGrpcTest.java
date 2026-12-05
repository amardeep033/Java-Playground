package com.eventrelay.serviceb.delivery;

import com.eventrelay.completions.v1.CompletionFeedGrpc;
import com.eventrelay.completions.v1.CompletionRequest;
import com.eventrelay.serviceb.auth.InternalServiceToken;
import com.eventrelay.serviceb.delivery.messaging.DeliveryStatusMessage;
import com.eventrelay.serviceb.delivery.persistence.DeliveryStore;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Metadata;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.MetadataUtils;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named = "RELAY_GRPC_TEST", matches = "true")
class CompletionGrpcTest {
    @Test void refusesPublicPlaintextListener() {
        var server = new CompletionGrpcServer(mock(CompletionController.class), mock(InternalServiceToken.class), "0.0.0.0", 0, "", "");
        assertThrows(IllegalArgumentException.class, server::start);
    }

    @Test void authenticatesAndReturnsCompleteAttemptHistory() throws Exception {
        var token = mock(InternalServiceToken.class);
        when(token.matches("Bearer valid")).thenReturn(true);
        var store = mock(DeliveryStore.class);
        var service = new CompletionService(store, token);
        var server = new CompletionGrpcServer(new CompletionController(service), token, "127.0.0.1", 0, "", "");
        server.start();
        var channel = ManagedChannelBuilder.forAddress("127.0.0.1", server.port()).usePlaintext().build();
        try {
            var request = CompletionRequest.newBuilder().setAfter(Instant.EPOCH.toString())
                    .setAfterId(new UUID(0, 0).toString()).setSize(20).build();
            var raw = CompletionFeedGrpc.newBlockingStub(channel);
            assertEquals(Status.Code.UNAUTHENTICATED, assertThrows(StatusRuntimeException.class,
                    () -> raw.listCompletions(request)).getStatus().getCode());
            verifyNoInteractions(store);
            var headers = new Metadata();
            headers.put(Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER), "Bearer valid");
            var stub = raw.withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers));
            var attempt = new DeliveryStatusMessage.Attempt(1, 200, null, Instant.EPOCH,
                    Instant.EPOCH.plusSeconds(1), "body", "text/plain", false);
            var message = new DeliveryStatusMessage(2, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                    UUID.randomUUID(), UUID.randomUUID(), "SUCCEEDED", 1, 1, 200, null, null,
                    Instant.EPOCH.plusSeconds(1), List.of(attempt));
            when(store.completions(Instant.EPOCH, new UUID(0, 0), 20)).thenReturn(List.of(message));
            var item = stub.listCompletions(request).getItems(0);
            assertEquals(message.deliveryId().toString(), item.getDeliveryId());
            assertFalse(item.hasError());
            assertEquals("body", item.getAttempts(0).getResponseBody());
            assertFalse(item.getAttempts(0).hasError());
            assertEquals(Status.Code.INVALID_ARGUMENT, assertThrows(StatusRuntimeException.class,
                    () -> stub.listCompletions(request.toBuilder().setSize(21).build())).getStatus().getCode());
        } finally {
            channel.shutdownNow();
            server.stop();
        }
    }
}
