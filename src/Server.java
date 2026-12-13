public class Server {
    public static void main(String[] args) {
        if (args.length != 1) {
            AppLog.warning("server_usage_error", "reason", "expected_one_port_argument");
            System.out.println("Input should be of the form: java -jar Server.jar <port>");
            System.exit(1);
        }
        int port;
        try {
            port = Integer.parseInt(args[0]);
        } catch (NumberFormatException e) {
            AppLog.warning("server_input_error", "reason", "port_must_be_an_integer");
            System.err.println("Server port must be an integer");
            System.exit(1);
            return;
        }
        if (port < 1 || port > 65535) {
            AppLog.warning("server_input_error", "reason", "port_out_of_range", "port", port);
            System.err.println("Server port must be between 1 and 65535");
            System.exit(1);
        }

        MessagingServer server = new MessagingServer(port);
        Runtime.getRuntime().addShutdownHook(new Thread(server::shutdown,
                "messaging-server-shutdown"));
        server.start(port);
    }
}