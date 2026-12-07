package com.example.grpc;

import com.example.grpc.service.BookService;
import io.grpc.Server;
import io.grpc.ServerBuilder;

public class ServerMain {
    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(System.getenv().getOrDefault("GRPC_PORT", "9090"));
        Server server = ServerBuilder.forPort(port).addService(new BookService()).build().start();
        Runtime.getRuntime().addShutdownHook(new Thread(server::shutdown));
        System.out.println("gRPC server listening on port " + server.getPort() + "; press Ctrl+C to stop.");
        server.awaitTermination();
    }
}
