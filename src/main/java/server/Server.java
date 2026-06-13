package server;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Path;
import java.nio.file.Paths;

public class Server {
    public static void main(String[] args) {
        int port = 6666;
        Path databasePath = Paths.get("bank-db.txt");
        try {
            BankDatabase database = new BankDatabase(databasePath);
            try (ServerSocket serverSocket = new ServerSocket(port)) {
                System.out.println("Bank server uruchomiony na porcie " + port);
                while (true) {
                    Socket clientSocket = serverSocket.accept();
                    System.out.println("Nowe połączenie: " + clientSocket.getRemoteSocketAddress());
                    Thread worker = new Thread(new ClientHandler(database, clientSocket));
                    worker.start();
                }
            }
        } catch (IOException e) {
            System.err.println("Nie można uruchomić serwera: " + e.getMessage());
        }
    }
}
