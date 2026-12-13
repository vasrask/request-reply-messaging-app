import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

public final class MessagingAppTests {
    private MessagingAppTests() {
    }

    public static void main(String[] args) throws Exception {
        testProtocolRoundTrip();
        testMalformedProtocolFrames();

        int port = findAvailablePort();
        MessagingServer server = new MessagingServer(port);
        Thread serverThread = new Thread(new Runnable() {
            @Override
            public void run() {
                server.start(port);
            }
        });
        serverThread.start();

        try {
            waitForServer(port);
            testInvalidRequests(port);
            testConcurrentClients(port);
            testDisconnectRecovery(port);
        } finally {
            server.shutdown();
            serverThread.join(5000);
            check(!serverThread.isAlive(), "server should stop after shutdown");
        }

        System.out.println("All messaging app tests passed.");
    }

    private static void testProtocolRoundTrip() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream output = new DataOutputStream(bytes);
        String[] arguments = {"user with spaces", "line one\nline two — café"};
        Protocol.writeRequest(output, 42L, 3, arguments);

        Protocol.Request request = Protocol.readRequest(
                new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
        check(request != null, "request should be parsed");
        check(request.getRequestId() == 42L, "request ID should be preserved");
        check(request.getOperationId() == 3, "operation ID should be preserved");
        checkArrayEquals(arguments, request.getArguments(), "request arguments should be preserved");

        bytes.reset();
        Protocol.writeResponse(output, Protocol.MessageType.ERROR, 42L, "invalid request");
        Protocol.Response response = Protocol.readResponse(
                new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
        check(response.getType() == Protocol.MessageType.ERROR, "response type should be parsed");
        check(response.getRequestId() == 42L, "response ID should be preserved");
        check("invalid request".equals(response.getPayload()), "response payload should be preserved");
    }

    private static void testMalformedProtocolFrames() throws IOException {
        expectIOException(new byte[] {0, 0}, "truncated frame length should be rejected");

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream output = new DataOutputStream(bytes);
        output.writeInt(4);
        output.writeByte(1);
        output.writeByte(1);
        expectIOException(bytes.toByteArray(), "truncated frame body should be rejected");

        bytes.reset();
        output = new DataOutputStream(bytes);
        output.writeInt(2);
        output.writeByte(2);
        output.writeByte(1);
        expectIOException(bytes.toByteArray(), "unsupported protocol version should be rejected");
    }

    private static void testInvalidRequests(int port) throws IOException {
        assertError(port, 101L, 99, new String[0], "Invalid function ID");
        assertError(port, 102L, 1, new String[0],
                "Invalid number of arguments for function 1");
        assertError(port, 103L, 2, new String[] {"not-a-number"}, "Invalid auth token");
    }

    private static void testConcurrentClients(int port) throws Exception {
        final int clientCount = 12;
        final CountDownLatch start = new CountDownLatch(1);
        ExecutorService clients = Executors.newFixedThreadPool(clientCount);
        List<Future<Protocol.Response>> results = new ArrayList<>();

        try {
            for (int i = 0; i < clientCount; i++) {
                final int clientNumber = i;
                results.add(clients.submit(new Callable<Protocol.Response>() {
                    @Override
                    public Protocol.Response call() throws Exception {
                        start.await();
                        return sendRequest(port, 200L + clientNumber, 1,
                                new String[] {"client" + (char) ('A' + clientNumber)});
                    }
                }));
            }

            start.countDown();
            Set<String> tokens = new HashSet<>();
            for (Future<Protocol.Response> result : results) {
                Protocol.Response response = result.get(10, TimeUnit.SECONDS);
                check(response.getType() == Protocol.MessageType.RESPONSE,
                        "concurrent account request should succeed");
                check(Integer.parseInt(response.getPayload()) > 0,
                        "account creation should return a token");
                tokens.add(response.getPayload());
            }
            check(tokens.size() == clientCount, "concurrent clients should receive distinct tokens");
        } finally {
            clients.shutdownNow();
        }
    }

    private static void testDisconnectRecovery(int port) throws IOException {
        try (Socket disconnected = new Socket("127.0.0.1", port)) {
            disconnected.shutdownOutput();
            check(disconnected.getInputStream().read() == -1,
                    "server should close a connection with no request");
        }

        try (Socket truncated = new Socket("127.0.0.1", port);
             DataOutputStream output = new DataOutputStream(truncated.getOutputStream())) {
            output.writeInt(20);
            output.writeByte(1);
            output.writeByte(1);
            output.flush();
        }

        Protocol.Response response = sendRequest(port, 301L, 1, new String[] {"afterdisconnect"});
        check(response.getType() == Protocol.MessageType.RESPONSE,
                "server should continue handling requests after disconnects");
    }

    private static void assertError(int port, long requestId, int operationId,
                                    String[] arguments, String expectedPayload) throws IOException {
        Protocol.Response response = sendRequest(port, requestId, operationId, arguments);
        check(response.getType() == Protocol.MessageType.ERROR,
                "invalid request should return an ERROR response");
        check(response.getRequestId() == requestId, "error should retain the request ID");
        check(expectedPayload.equals(response.getPayload()),
                "error payload should be " + expectedPayload + " but was " + response.getPayload());
    }

    private static Protocol.Response sendRequest(int port, long requestId, int operationId,
                                                String[] arguments) throws IOException {
        try (Socket socket = new Socket("127.0.0.1", port)) {
            socket.setSoTimeout(5000);
            DataInputStream input = new DataInputStream(socket.getInputStream());
            DataOutputStream output = new DataOutputStream(socket.getOutputStream());
            Protocol.writeRequest(output, requestId, operationId, arguments);
            return Protocol.readResponse(input);
        }
    }

    private static int findAvailablePort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    private static void waitForServer(int port) throws Exception {
        long deadline = System.currentTimeMillis() + 5000;
        IOException lastError = null;
        while (System.currentTimeMillis() < deadline) {
            try (Socket socket = new Socket("127.0.0.1", port)) {
                return;
            } catch (IOException e) {
                lastError = e;
                Thread.sleep(25);
            }
        }
        throw new IOException("Server did not start listening", lastError);
    }

    private static void expectIOException(byte[] bytes, String message) {
        try {
            Protocol.readRequest(new DataInputStream(new ByteArrayInputStream(bytes)));
            throw new AssertionError(message);
        } catch (IOException expected) {
            // Expected malformed input.
        }
    }

    private static void checkArrayEquals(String[] expected, String[] actual, String message) {
        check(expected.length == actual.length, message);
        for (int i = 0; i < expected.length; i++) {
            check(expected[i].equals(actual[i]), message);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
