import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.util.concurrent.atomic.AtomicLong;

public class MessagingClient implements AutoCloseable {
    private static final AtomicLong NEXT_REQUEST_ID = new AtomicLong(1);
    private final Socket socket;
    private final DataOutputStream out;
    private final DataInputStream in;

    public MessagingClient(String serverIp, int serverPort) throws IOException {
        this.socket = new Socket(serverIp, serverPort);
        this.out = new DataOutputStream(socket.getOutputStream());
        this.in = new DataInputStream(socket.getInputStream());
    }

    public void runFunction(int functionId, String[] functionArgs) throws IOException {
        long requestId = NEXT_REQUEST_ID.getAndIncrement();
        Protocol.writeRequest(out, requestId, functionId, functionArgs);
        Protocol.Response response = Protocol.readResponse(in);
        if (response.getRequestId() != requestId) {
            throw new IOException("Response request ID does not match");
        }
        if (response.getType() == Protocol.MessageType.ERROR) {
            System.out.println("Request error: " + response.getPayload());
            return;
        }
        processResponse(response.getPayload(), functionId);
    }

    private void processResponse(String response, int functionId) {
        switch (functionId) {
            case 1:
                handleCreateAccountResponse(Integer.parseInt(response));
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

    public void close() {
        try {
            socket.close();
        } catch (IOException e) {
            System.err.println("Unable to close connection: " + e.getMessage());
        }
    }
}


