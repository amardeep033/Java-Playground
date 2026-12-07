package com.example.grpc.service;

import com.example.grpc.proto.*;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

public class BookService extends BookServiceGrpc.BookServiceImplBase {
    private final ConcurrentMap<String, Book> books = new ConcurrentHashMap<>();

    @Override
    public void createBook(CreateBookRequest request, StreamObserver<Book> response) {
        if (!validDetails(request.getTitle(), request.getAuthor(), response))
            return;
        Book book = Book.newBuilder().setId(UUID.randomUUID().toString())
                .setTitle(request.getTitle()).setAuthor(request.getAuthor()).build();
        books.put(book.getId(), book);
        response.onNext(book);
        response.onCompleted();
    }

    @Override
    public void getBook(BookId request, StreamObserver<Book> response) {
        if (!validId(request.getId(), response))
            return;
        Book book = books.get(request.getId());
        if (book == null) {
            notFound(response);
            return;
        }
        response.onNext(book);
        response.onCompleted();
    }

    @Override
    public void updateBook(UpdateBookRequest request, StreamObserver<Book> response) {
        if (!validId(request.getId(), response) || !validDetails(request.getTitle(), request.getAuthor(), response))
            return;
        Book book = Book.newBuilder().setId(request.getId()).setTitle(request.getTitle()).setAuthor(request.getAuthor())
                .build();
        if (books.replace(request.getId(), book) == null) {
            notFound(response);
            return;
        }
        response.onNext(book);
        response.onCompleted();
    }

    @Override
    public void deleteBook(BookId request, StreamObserver<DeleteBookResponse> response) {
        if (!validId(request.getId(), response))
            return;
        if (books.remove(request.getId()) == null) {
            notFound(response);
            return;
        }
        response.onNext(DeleteBookResponse.newBuilder().setId(request.getId()).build());
        response.onCompleted();
    }

    private static boolean validId(String id, StreamObserver<?> response) {
        if (!id.isBlank())
            return true;
        response.onError(Status.INVALID_ARGUMENT.withDescription("id is required").asRuntimeException());
        return false;
    }

    private static boolean validDetails(String title, String author, StreamObserver<?> response) {
        if (!title.isBlank() && !author.isBlank())
            return true;
        response.onError(Status.INVALID_ARGUMENT.withDescription("title and author are required").asRuntimeException());
        return false;
    }

    private static void notFound(StreamObserver<?> response) {
        response.onError(Status.NOT_FOUND.withDescription("book not found").asRuntimeException());
    }
}
