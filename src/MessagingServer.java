import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.*;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.ThreadLocalRandom;

public class MessagingServer {
    private static final int MAX_CLIENT_THREADS = 10;
    private static final int MAX_QUEUED_CLIENTS = 100;

    private final ArrayList<Account> accounts;

    public MessagingServer(int port) {
        this.accounts = new ArrayList<>();
    }

    public void start(int portNumber) {
        ThreadPoolExecutor clientPool = new ThreadPoolExecutor(
                MAX_CLIENT_THREADS,
                MAX_CLIENT_THREADS,
                0L,
                TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(MAX_QUEUED_CLIENTS));
        try (ServerSocket serverSocket = new ServerSocket(portNumber)) {
            System.out.println("Server is listening on port " + portNumber);

            while (true) {
                Socket clientSocket = serverSocket.accept();
                System.out.println("Accepted connection from " + clientSocket.getInetAddress());

                try {
                    clientPool.execute(new ServerThread(clientSocket, this));
                } catch (RejectedExecutionException e) {
                    System.err.println("Server is at capacity; rejecting connection from "
                            + clientSocket.getInetAddress());
                    try {
                        clientSocket.close();
                    } catch (IOException closeError) {
                        System.err.println("Could not close rejected client connection: "
                                + closeError.getMessage());
                    }
                }
            }
        } catch (IOException e) {
            e.printStackTrace();
        } finally {
            clientPool.shutdownNow();
        }
    }

    public synchronized int createAccount(String username) {
        for (Account acc : accounts) {
            if (acc.getUsername().equals(username)) {
                return -1;
            }
        }
        if (!username.matches("^[a-zA-Z]+$")){
            return -2;
        }

        int authToken = generateAuthToken();
        accounts.add(new Account(username, authToken, new ArrayList<>()));
        return authToken;
    }

    private int generateAuthToken() {
        int authToken;
        do {
            authToken = ThreadLocalRandom.current().nextInt(1000, 10000);
        } while (checkIfAccountExists(authToken) != null);
        return authToken;
    }

    public synchronized String showAccounts(int authToken) {
        Account acc = checkIfAccountExists(authToken);
        if (acc == null){
            return "Invalid Auth Token";
        }

        ArrayList<String> accountsList = new ArrayList<>();
        int i = 1;
        for (Account account : accounts) {
            accountsList.add(i++ + ". " + account.getUsername());
        }
        String response = String.join("/",accountsList);
        return response;
    }

    public synchronized String sendMessage(int authToken, String recipient, String messageBody) {
        Account acc = checkIfAccountExists(authToken);
        if (acc == null){
            return "Invalid Auth Token";
        }

        Account rec = null;
        boolean recipientExists = false;
        for (Account account : accounts) {
            if (account.getUsername().equals(recipient)) {
                recipientExists = true;
                rec = account;
                break;
            }
        }
        if (!recipientExists){
            return "User does not exist";
        }
        int id = rec.getMessageIdCounter() + 1;
        rec.setMessageIdCounter(id);

        Message message = new Message(false,acc.getUsername(),rec.getUsername(),messageBody,id);

        rec.getMessageBox().add(message);

        return "OK";
    }

    public synchronized String showInbox(int authToken) {
        Account acc = checkIfAccountExists(authToken);
        if (acc == null){
            return "Invalid Auth Token";
        }

        ArrayList<String> messagesList = new ArrayList<>();
        for (Message message : acc.getMessageBox()) {
            String suffix = "";
            if (message.getIsRead() == false){
                suffix = "*";
            }
            messagesList.add(message.getId() + ". from: " + message.getSender() + suffix);
        }
        String response = String.join("/",messagesList);
        return response;
    }

    public synchronized String readMessage(int authToken, int messageId) {
        Account acc = checkIfAccountExists(authToken);
        if (acc == null){
            return "Invalid Auth Token";
        }

        List<Message> messageBox = acc.getMessageBox();

        Message mess = null;
        for (Message message : messageBox) {
            if (message.getId() == messageId) {
                if (!message.getIsRead()) {
                    message.setIsRead(true);
                    mess = message;
                    break;
                }
            }
        }
        if (mess == null){
            return "Message ID does not exist";
        }
        else{
            return "(" + mess.getSender() + ") " + mess.getBody();
        }
    }

    public synchronized String deleteMessage(int authToken, int messageId) {
        Account acc = checkIfAccountExists(authToken);
        if (acc == null){
            return "Invalid Auth Token";
        }

        List<Message> messageBox = acc.getMessageBox();

        for (Iterator<Message> iterator = messageBox.iterator(); iterator.hasNext();) {
            Message message = iterator.next();
            if (message.getId() == messageId) {
                iterator.remove();
                return "OK";
            }
        }

        return "Message does not exist";
    }

    public synchronized Account checkIfAccountExists(int authToken){
        Account acc = null;
        for (Account account : accounts) {
            if (account.getAuthToken() == authToken) {
                acc = account;
                break;
            }
        }
            return acc;
    }
    public static void main(String[] args, int portNumber) {
        MessagingServer server = new MessagingServer(portNumber);
        server.start(portNumber);
    }
}
