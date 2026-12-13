# Request–Reply Messaging App (Java Sockets)

A simple client–server messaging application built in Java using **Sockets**, **I/O Streams**, and **Threads**.  
Each client communicates with the server via a request–reply protocol: the client sends a request, the server responds, and the connection is closed.
Multiple clients can create accounts, send messages to each other, and retrieve their inbox — all managed dynamically in memory by the server.

---

## Τechnologies Used

- Java SE 8+  
- TCP/IP Sockets  
- Multithreading  
- I/O Streams (ObjectInputStream / ObjectOutputStream)

---

##  Overview

| Class | Description |
|-------|--------------|
| **Message** | Represents a message with a unique message ID and sender/receiver info. |
| **Account** | Represents a user account. Includes a counter to assign unique message IDs. |
| **MessagingClient** | Manages client–side socket connection, sends requests, and reads server responses. |
| **MessagingServer** | Listens for incoming requests, manages all accounts and messages, and handles responses. |
| **ServerThread** | Handles requests from an individual client socket in a bounded server thread pool. |
| **Client** | Main entry point for running the client application. |
| **Server** | Main entry point for running the server application. |

---

## Building and Running the Application

### Running Tests

The tests use only the Java standard library. Compile the application and test sources, then run the test runner:

```
javac -d out src/*.java tests/*.java
java -cp out MessagingAppTests
```

The suite checks protocol frame parsing, concurrent client requests, disconnect recovery, and structured errors for invalid requests.

### Linux Quick Start

Start the server in one terminal. The port defaults to `5000`:

```
chmod +x scripts/run.sh
./scripts/run.sh server [port]
```

In another terminal, run a client. Use `127.0.0.1` when the server is on the same machine; otherwise use the server machine's IP address:

```
./scripts/run.sh client <server_ip> <port> <function_id> <arg> [arg...]
./scripts/run.sh client 127.0.0.1 5000 1 nikolsos
```

Example:

```
./scripts/run.sh client 127.0.0.1 5000 1 thens
./scripts/run.sh client 127.0.0.1 5000 3 <nikolsos_token> thens "Hello from Ubuntu"
```

The server runs in the foreground; stop it with `Ctrl+C`. The launcher compiles the source into `out/` before each run. Set `JAVA`, `JAVAC`, or `BUILD_DIR` in the environment to select alternate Java commands or a build directory.

### Manual Build and Run

Compile the source code:

```
javac -d out src/*.java
```

Create executable JAR files:

```
jar cfm Server.jar manifests/ServerManifest.txt -C out .
jar cfm Client.jar manifests/ClientManifest.txt -C out .
```

Run the server:

```
java -jar Server.jar <port>
```

Run a client:

```
java -jar Client.jar <server_ip> <port> <FN_ID> <args>
```
> Note: Make sure each client session is run in its own terminal window.

## Supported Operations
|FN_ID |	Function |	Syntax |	Description|
|------| ------------|---------|---------------|
|1|	Create Account|	`java client <ip> <port> 1 <username>`|Creates a new account and returns a unique authentication token.|
|2|	Show Accounts|`java client <ip> <port> 2 <authToken>`|Displays a list of all registered users.|
|3|	Send Message|`java client <ip> <port> 3 <authToken> <recipient> <message_body>`|Sends a message to the specified recipient.|
|4|	Show Inbox|`java client <ip> <port> 4 <authToken>`	|Displays all messages for the user (unread messages are marked with *).|
|5|Read Message|`java client <ip> <port> 5 <authToken> <message_id>`|Displays the content of a message and marks it as read.|
|6|Delete Message|`java client <ip> <port> 6 <authToken> <message_id>`|Deletes the specified message.|

## Authentication Tokens
Each account receives a unique authToken upon creation. This token must be used in all subsequent client requests to:
-- Prevent users from reading other users’ data.
-- Prevent message spoofing.
The server maintains an in-memory mapping between tokens and user accounts.

## Notes
- Server and client diagnostics are given through `java.util.logging` as structured JSON events. Entries include event names, relevant request/operation IDs, and exception details. Request validation failures are returned to clients with a specific reason and reported on standard error.
- All data (accounts, messages) exist only during runtime — no files are used.
- The server handles up to 10 client requests concurrently using a fixed-size thread pool and queues up to 100 additional connections. Connections beyond that capacity are closed.
- Account and message operations synchronize access to the server's shared in-memory state.
- Connections follow a request–reply pattern (one request per connection).
- Each wire frame starts with a 4-byte big-endian frame length (excluding the prefix), followed by a 1-byte protocol version, 1-byte message type (`REQUEST`, `RESPONSE`, or `ERROR`), and 8-byte request ID. A request then carries a 4-byte operation ID, a 4-byte argument count, and arguments encoded as a 4-byte UTF-8 byte length plus bytes; a response or error carries one string encoded the same way. This preserves spaces and line breaks in message bodies.
- Frames are limited to 1 MiB. Unsupported versions, malformed frames, invalid operation IDs, incorrect argument counts, and invalid numeric arguments are rejected; the server returns a structured `ERROR` response for invalid requests and closes malformed or truncated connections.
- Client connections use a 10-second connect and response timeout by default. The timeout can be changed from Java with `new MessagingClient(serverIp, port, timeoutMillis)`.

## Author
Vasiliki Raskopoulou

---
This project was developed as part of a Network Programming Assignment, focused on socket-based communication and multithreading in Java.