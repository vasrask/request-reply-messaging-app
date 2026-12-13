import java.io.IOException;
import java.util.Arrays;

public class Client {
    public static void main(String[] args) {
        if (args.length < 4) {
            AppLog.warning("client_usage_error", "reason", "missing_arguments");
            System.err.println("Input should be of the form: java -jar Client.jar <serverIp> <serverPort> <functionId> <arg1> [arg2] [arg3] ...");
            System.exit(1);
        }

        String serverIp = args[0];
        int serverPort = -1;
        try {
            serverPort = Integer.parseInt(args[1]);
            int functionId = Integer.parseInt(args[2]);
            String[] arguments = Arrays.copyOfRange(args, 3, args.length);

            try (MessagingClient client = new MessagingClient(serverIp, serverPort)) {
                client.runFunction(functionId, arguments);
            }
        } catch (NumberFormatException e) {
            AppLog.warning("client_input_error", "reason", "port_and_function_id_must_be_integers");
            System.err.println("Server port and function ID must be integers");
            System.exit(1);
        } catch (IOException e) {
            AppLog.failure("client_communication_failed", e,
                    "server", serverIp, "port", serverPort);
            System.err.println("Connection or communication failed: " + e.getMessage());
            System.exit(1);
        }
    }
}