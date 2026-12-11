import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.net.Socket;

public class ServerThread implements Runnable {
    private final Socket clientSocket;
    private final MessagingServer server;

    public ServerThread(Socket clientSocket, MessagingServer server) {
        this.clientSocket = clientSocket;
        this.server = server;
    }

    @Override
    public void run() {
        try (Socket socket = clientSocket;
             DataInputStream input = new DataInputStream(socket.getInputStream());
             DataOutputStream output = new DataOutputStream(socket.getOutputStream())) {
            Protocol.Request request = Protocol.readRequest(input);
            if (request == null) {
                return;
            }

            try {
                String response = processRequest(request);
                Protocol.writeResponse(output, Protocol.MessageType.RESPONSE,
                        request.getRequestId(), response);
            } catch (IllegalArgumentException e) {
                try {
                    Protocol.writeResponse(output, Protocol.MessageType.ERROR,
                            request.getRequestId(), e.getMessage());
                } catch (IOException writeError) {
                    System.err.println("Could not send error response: " + writeError.getMessage());
                }
            }
        } catch (EOFException e) {
            System.err.println("Client disconnected during a protocol message");
        } catch (IOException e) {
            System.err.println("Client connection error: " + e.getMessage());
        }
    }

    private String processRequest(Protocol.Request request) {
        String[] arguments = request.getArguments();
        int operationId = request.getOperationId();
        int expectedArguments;
        switch (operationId) {
            case 1:
            case 2:
            case 4:
                expectedArguments = 1;
                break;
            case 3:
                expectedArguments = 3;
                break;
            case 5:
            case 6:
                expectedArguments = 2;
                break;
            default:
                throw new IllegalArgumentException("Invalid function ID");
        }
        if (arguments.length != expectedArguments) {
            throw new IllegalArgumentException("Invalid number of arguments for function " + operationId);
        }

        try {
            switch (operationId) {
                case 1:
                    return Integer.toString(server.createAccount(arguments[0]));
                case 2:
                    return server.showAccounts(parseInteger(arguments[0], "auth token"));
                case 3:
                    return server.sendMessage(parseInteger(arguments[0], "auth token"),
                            arguments[1], arguments[2]);
                case 4:
                    return server.showInbox(parseInteger(arguments[0], "auth token"));
                case 5:
                    return server.readMessage(parseInteger(arguments[0], "auth token"),
                            parseInteger(arguments[1], "message ID"));
                case 6:
                    return server.deleteMessage(parseInteger(arguments[0], "auth token"),
                            parseInteger(arguments[1], "message ID"));
                default:
                    throw new IllegalArgumentException("Invalid function ID");
            }
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid numeric argument");
        }
    }

    private int parseInteger(String value, String fieldName) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid " + fieldName);
        }
    }
}
