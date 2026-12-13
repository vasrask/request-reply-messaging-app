import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicLong;

public class MessagingClient implements AutoCloseable {
    private static final AtomicLong NEXT_REQUEST_ID = new AtomicLong(1);
    private static final int DEFAULT_TIMEOUT_MILLIS = 10_000;
    private final Socket socket;
    private final DataOutputStream out;
    private final DataInputStream in;
    private boolean closed;

    public MessagingClient(String serverIp, int serverPort) throws IOException {
        this(serverIp, serverPort, DEFAULT_TIMEOUT_MILLIS);
    }

    public MessagingClient(String serverIp, int serverPort, int timeoutMillis) throws IOException {
        if (timeoutMillis < 0) {
            throw new IllegalArgumentException("Timeout cannot be negative");
        }
        this.socket = new Socket();
        this.socket.connect(new InetSocketAddress(serverIp, serverPort), timeoutMillis);
        this.socket.setSoTimeout(timeoutMillis);
        this.socket.setTcpNoDelay(true);
        this.socket.setKeepAlive(true);
        this.out = new DataOutputStream(socket.getOutputStream());
        this.in = new DataInputStream(socket.getInputStream());
    }

    public synchronized void runFunction(int functionId, String[] functionArgs) throws IOException {
        if (closed || socket.isClosed()) {
            throw new IOException("Client connection is closed");
        }
        long requestId = NEXT_REQUEST_ID.getAndIncrement();
        Protocol.writeRequest(out, requestId, functionId, functionArgs);
        Protocol.Response response;
        try {
            response = Protocol.readResponse(in);
        } catch (SocketTimeoutException e) {
            throw new SocketTimeoutException("Timed out waiting for server response");
        }
        if (response.getRequestId() != requestId) {
            throw new IOException("Response request ID does not match");
        }
        if (response.getType() == Protocol.MessageType.ERROR) {
            AppLog.warning("server_rejected_request",
                    "request_id", requestId,
                    "operation_id", functionId,
                    "reason", response.getPayload());
            System.err.println("Request failed: " + response.getPayload());
            return;
        }
        processResponse(response.getPayload(), functionId);
    }

    private void processResponse(String response, int functionId) throws IOException {
        switch (functionId) {
            case 1:
                try {
                    handleCreateAccountResponse(Integer.parseInt(response));
                } catch (NumberFormatException e) {
                    throw new IOException("Server returned an invalid create-account response");
                }
                break;
            case 2:
                handleShowAccountsResponse(response);
                break;
            case 3:
                handleSendMessageResponse(response);
                break;
            case 4:
                handleShowInboxResponse(response);
                break;
            case 5:
                handleReadMessageResponse(response);
                break;
            case 6:
                handleDeleteMessageResponse(response);
                break;
            default:
                System.out.println("Unknown functionId: " + functionId);
        }
    }

    private void handleCreateAccountResponse(int response) {
        switch (response) {
            case -1:
                System.out.println("Sorry, the user already exists");
                break;
            case -2:
                System.out.println("Invalid Username");
                break;
            default:
                System.out.println(response);
        }
    }

    private void handleShowAccountsResponse(String response) {
        if (response == null) {
            System.out.println("There are no accounts");
        }
        else{
            System.out.println(response.replace('/','\n'));
        }
    }

    private void handleSendMessageResponse(String response) {
        switch (response) {
            case "OK":
                System.out.println("OK");
                break;
            case "User does not exist":
                System.out.println("User does not exist");
                break;
        }
    }

    private void handleShowInboxResponse(String response) {
        if (response == null) {
            System.out.println("There are no messages");
        }
        else{
            System.out.println(response.replace('/', '\n'));
        }
    }

    private void handleReadMessageResponse(String response) {
        switch (response) {
            case "Message ID does not exist":
                System.out.println("Message ID does not exist");
                break;
            default:
                System.out.println(response);
        }
    }

    private void handleDeleteMessageResponse(String response) {
        switch (response) {
            case "OK":
                System.out.println("OK");
                break;
            case "Message does not exist":
                System.out.println("Message does not exist");
                break;
        }
    }

    public synchronized void close() throws IOException {
        if (closed) {
            return;
        }
        closed = true;
        try {
            socket.close();
        } catch (IOException e) {
            throw new IOException("Unable to close connection: " + e.getMessage(), e);
        }
    }
}


