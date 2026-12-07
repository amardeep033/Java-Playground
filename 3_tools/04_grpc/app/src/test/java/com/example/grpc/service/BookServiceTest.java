package com.example.grpc.service;

import com.example.grpc.proto.*;
import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.ManagedChannelBuilder;
import io.grpc.ServerBuilder;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BookServiceTest {
    @Test
    void crudAndErrorsOverGrpc() throws Exception {
        Server server = ServerBuilder.forPort(0).directExecutor().addService(new BookService()).build().start();
        ManagedChannel channel = ManagedChannelBuilder.forAddress("localhost", server.getPort()).usePlaintext().directExecutor().build();
        try {
            var client = BookServiceGrpc.newBlockingStub(channel);
            assertEquals(Status.Code.INVALID_ARGUMENT, assertThrows(StatusRuntimeException.class,
                    () -> client.createBook(CreateBookRequest.getDefaultInstance())).getStatus().getCode());
            Book created = client.createBook(CreateBookRequest.newBuilder().setTitle("First").setAuthor("Author").build());
            BookId id = BookId.newBuilder().setId(created.getId()).build();
            assertEquals(created, client.getBook(id));
            Book updated = client.updateBook(UpdateBookRequest.newBuilder().setId(id.getId()).setTitle("Second").setAuthor("Author").build());
            assertEquals("Second", client.getBook(id).getTitle());
            assertEquals(created.getId(), updated.getId());
            assertEquals(id.getId(), client.deleteBook(id).getId());
            assertEquals(Status.Code.NOT_FOUND, assertThrows(StatusRuntimeException.class, () -> client.getBook(id)).getStatus().getCode());
            assertEquals(Status.Code.NOT_FOUND, assertThrows(StatusRuntimeException.class, () -> client.deleteBook(id)).getStatus().getCode());
            assertEquals(Status.Code.NOT_FOUND, assertThrows(StatusRuntimeException.class,
                    () -> client.updateBook(UpdateBookRequest.newBuilder().setId(id.getId()).setTitle("x").setAuthor("y").build())).getStatus().getCode());
        } finally {
            channel.shutdownNow();
            server.shutdownNow();
        }
    }
}
