package com.example.grpc;

import com.example.grpc.proto.*;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.StatusRuntimeException;
import java.util.concurrent.TimeUnit;

public class ClientMain {
    public static void main(String[] args) throws InterruptedException {
        int port = Integer.parseInt(System.getenv().getOrDefault("GRPC_PORT", "9090"));
        ManagedChannel channel = ManagedChannelBuilder.forAddress("localhost", port).usePlaintext().build();
        try {
            var client = BookServiceGrpc.newBlockingStub(channel).withDeadlineAfter(10, TimeUnit.SECONDS);
            
            Book created = client.createBook(
                    CreateBookRequest.newBuilder().setTitle("Clean Code").setAuthor("Robert Martin").build());
            System.out.println("CREATE:\n" + created);
            
            BookId id = BookId.newBuilder().setId(created.getId()).build();
            System.out.println("GET:\n" + client.getBook(id));

            System.out.println("UPDATE:\n" + client.updateBook(UpdateBookRequest.newBuilder().setId(id.getId())
                    .setTitle("Clean Code, updated").setAuthor("Robert Martin").build()));

            System.out.println("DELETE:\n" + client.deleteBook(id));
            
            try {
                client.getBook(id);
            } catch (StatusRuntimeException e) {
                System.out.println("GET after delete: " + e.getStatus());
            }
        } finally {
            channel.shutdownNow().awaitTermination(5, TimeUnit.SECONDS);
        }
    }
}

// grpc-netty-shaded Provides the HTTP/2 network transport for gRPC client and server communication.
// grpc-protobuf Serializes and deserializes Protobuf messages for gRPC.
// grpc-stub Provides support for gRPC client stubs and server-side RPC handlers.
// javax.annotation-api Provides annotations such as @Generated required by generated gRPC Java code.

// protobuf-maven-plugin Automates Java code generation from .proto files during Maven build.
// protoc Compiles .proto files into Java message classes.
// protoc-gen-grpc-java Generates gRPC client stubs and server service classes from .proto files.
