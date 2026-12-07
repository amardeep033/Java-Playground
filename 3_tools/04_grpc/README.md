# 04 gRPC + Java: Book CRUD

A small Java gRPC server and client with four book operations. Books live in a
thread-safe in-memory map; there is no database, and restarting the server clears them.

## 1. Run And Observe

### 1.1 Start The Server

Requires Java 21+ and Maven. From `04_grpc/`, run:

```bash
./run.sh
```

The first build needs network access to download Maven dependencies and the
Protocol Buffers compiler. Keep this terminal open; Ctrl+C stops the server.
The default port is `9090`. If occupied, stop the other service or start with
`GRPC_PORT=9091 ./run.sh`.

### 1.2 Call All Four APIs

In another terminal, from the same directory:

```bash
./run.sh client
# Or, if the server uses a different port:
GRPC_PORT=9091 ./run.sh client
```

The client creates a book, reads it by the returned ID, updates it, deletes it,
and tries reading it again. Output shows the generated ID and each response;
the final call reports `NOT_FOUND`. Each run creates a fresh book and removes it.
Both programs use plaintext locally for this learning example.

Run the automated local gRPC test with:

```bash
mvn -f app/pom.xml test
```

### 1.3 Try Individual Calls With grpcurl (Optional)

If `grpcurl` is installed, use the local proto file for the schema. The server
does not enable reflection. Run these commands in another terminal:

```bash
grpcurl -plaintext -import-path app/src/main/proto -proto book.proto \
  -d '{"title":"Clean Code","author":"Robert Martin"}' localhost:9090 books.BookService/CreateBook
# Copy the returned id into ID:
ID='paste-id-here'
grpcurl -plaintext -import-path app/src/main/proto -proto book.proto \
  -d "{\"id\":\"$ID\"}" localhost:9090 books.BookService/GetBook
grpcurl -plaintext -import-path app/src/main/proto -proto book.proto \
  -d "{\"id\":\"$ID\",\"title\":\"Updated title\",\"author\":\"Robert Martin\"}" localhost:9090 books.BookService/UpdateBook
grpcurl -plaintext -import-path app/src/main/proto -proto book.proto \
  -d "{\"id\":\"$ID\"}" localhost:9090 books.BookService/DeleteBook
```

Replace `localhost:9090` if you changed the port. grpcurl accepts JSON for
convenience and converts it to protobuf messages on the wire.

## 2. How It Works

| Part | Responsibility |
| --- | --- |
| [book.proto](app/src/main/proto/book.proto) | Defines the service, four RPCs, and request/response message fields. |
| Maven build | Runs `protoc` and the gRPC Java generator; generated sources are in `app/target/generated-sources/`. |
| [ServerMain](app/src/main/java/com/example/grpc/ServerMain.java) | Starts the gRPC server and registers the service. |
| [BookService](app/src/main/java/com/example/grpc/service/BookService.java) | Implements generated service methods and stores books in a concurrent map. |
| [ClientMain](app/src/main/java/com/example/grpc/ClientMain.java) | Opens a channel, calls the generated blocking stub, and closes the channel. |

| RPC | Request | Response | Behavior |
| --- | --- | --- | --- |
| `CreateBook` | title, author | Book | Creates a book with a generated UUID. |
| `GetBook` | id | Book | Reads one book. |
| `UpdateBook` | id, title, author | Book | Replaces both fields of an existing book. |
| `DeleteBook` | id | deleted id | Removes one book. |

Every RPC here is **unary**: one request and one response. gRPC normally uses
HTTP/2 and serializes these messages as Protocol Buffers. A blocking stub waits
for each reply; the server sends a successful response with `onNext` followed
by `onCompleted`, or an error with `onError`. Blank required values return
`INVALID_ARGUMENT`; an unknown ID returns `NOT_FOUND`. Proto3 strings default
to an empty string when omitted, so this example validates them explicitly.

The map's `replace` and `remove` operations are atomic for each ID. Data is
local to the server process, and concurrent updates to the same book are
last-writer-wins. There is no authentication, TLS, persistence, or list API.
