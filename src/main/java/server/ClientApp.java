package server;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;

public class ClientApp {
    private static boolean adminMode = false;

    public static void main(String[] args) {
        String host = "localhost";
        int port = 6666;
        try (Socket socket = new Socket(host, port);
             BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
             PrintWriter writer = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8);
             Scanner scanner = new Scanner(System.in, StandardCharsets.UTF_8)) {
            String welcome = reader.readLine();
            System.out.println(welcome);
            boolean running = true;
            while (running) {
                showMenu(adminMode);
                String input = scanner.nextLine().trim();
                if (input.isBlank()) {
                    continue;
                }
                if (input.equalsIgnoreCase("QUIT") || input.equalsIgnoreCase("EXIT")) {
                    writer.println("EXIT");
                    System.out.println(reader.readLine());
                    running = false;
                    continue;
                }
                String request = buildRequest(input, scanner);
                if (request == null) {
                    continue;
                }
                writer.println(request);
                String response = reader.readLine();
                if (response == null) {
                    System.out.println("Połączenie przerwane przez serwer.");
                    break;
                }
                updateAdminMode(request, response);
                if (request.equalsIgnoreCase("LOGOUT")) {
                    adminMode = false;
                }
                printResponse(response);
                pause(scanner);
            }
        } catch (IOException e) {
            System.err.println("Błąd połączenia: " + e.getMessage());
        }
    }

    private static void showMenu(boolean adminMode) {
        System.out.println("Wybierz komendę:");
        System.out.println("  LOGIN - zaloguj się");
        System.out.println("  BALANCE - sprawdź saldo");
        System.out.println("  DEPOSIT - wpłać środki");
        System.out.println("  WITHDRAW - wypłać środki");
        System.out.println("  TRANSFER - przelej środki");
        System.out.println("  LOGOUT - wyloguj się");
        System.out.println("  HELP - pomoc");
        System.out.println("  EXIT - zakończ klienta");
        if (adminMode) {
            System.out.println("  ADMIN_ADD - dodaj konto (admin)");
            System.out.println("  ADMIN_EDIT - edytuj konto (admin)");
            System.out.println("  ADMIN_REMOVE - usuń konto (admin)");
            System.out.println("  LOGS - wyświetl logi (admin)");
        }
        System.out.print("> ");
    }

    private static String buildRequest(String input, Scanner scanner) {
        String command = input.trim().toUpperCase();
        switch (command) {
            case "LOGIN":
                System.out.print("Login (numer konta lub PESEL): ");
                String login = scanner.nextLine().trim();
                System.out.print("Hasło: ");
                String password = scanner.nextLine().trim();
                return String.format("LOGIN|%s|%s", login, password);
            case "BALANCE":
                return "BALANCE";
            case "DEPOSIT":
                System.out.print("Kwota do wpłaty: ");
                String deposit = scanner.nextLine().trim();
                return String.format("DEPOSIT|%s", deposit);
            case "WITHDRAW":
                System.out.print("Kwota do wypłaty: ");
                String withdraw = scanner.nextLine().trim();
                return String.format("WITHDRAW|%s", withdraw);
            case "TRANSFER":
                System.out.print("Numer konta docelowego: ");
                String target = scanner.nextLine().trim();
                System.out.print("Kwota: ");
                String amount = scanner.nextLine().trim();
                return String.format("TRANSFER|%s|%s", target, amount);
            case "LOGOUT":
                return "LOGOUT";
            case "HELP":
                return "HELP";
            case "ADMIN_ADD":
                System.out.print("Imię: ");
                String firstName = scanner.nextLine().trim();
                System.out.print("Nazwisko: ");
                String lastName = scanner.nextLine().trim();
                System.out.print("PESEL: ");
                String pesel = scanner.nextLine().trim();
                System.out.print("Hasło: ");
                String adminPassword = scanner.nextLine().trim();
                System.out.print("Saldo początkowe: ");
                String initialBalance = scanner.nextLine().trim();
                return String.format("ADMIN_ADD|%s|%s|%s|%s|%s", firstName, lastName, pesel, adminPassword, initialBalance);
            case "ADMIN_EDIT":
                System.out.print("Numer konta: ");
                String editAccount = scanner.nextLine().trim();
                System.out.print("Nowe imię: ");
                String editFirstName = scanner.nextLine().trim();
                System.out.print("Nowe nazwisko: ");
                String editLastName = scanner.nextLine().trim();
                System.out.print("Nowy PESEL: ");
                String editPesel = scanner.nextLine().trim();
                return String.format("ADMIN_EDIT|%s|%s|%s|%s", editAccount, editFirstName, editLastName, editPesel);
            case "ADMIN_REMOVE":
                System.out.print("Numer konta: ");
                String removeAccount = scanner.nextLine().trim();
                return String.format("ADMIN_REMOVE|%s", removeAccount);
            case "LOGS":
                return "LOGS";
            default:
                System.out.println("Nieznana komenda. Użyj HELP.");
                return null;
        }
    }

    private static void printResponse(String response) {
        String[] parts = response.split("\\|", 2);
        if (parts.length < 2) {
            System.out.println(response);
            return;
        }
        if (parts[0].equalsIgnoreCase("OK")) {
            System.out.println(parts[1]);
        } else if (parts[0].equalsIgnoreCase("ERROR")) {
            System.out.println("Błąd: " + parts[1]);
        } else if (parts[0].equalsIgnoreCase("BYE")) {
            System.out.println(parts[1]);
        } else {
            System.out.println(response);
        }
    }

    private static void updateAdminMode(String request, String response) {
        if (!request.toUpperCase().startsWith("LOGIN|")) {
            return;
        }
        if (!response.startsWith("OK|")) {
            adminMode = false;
            return;
        }
        String[] parts = response.split("\\|", 3);
        if (parts.length >= 3) {
            adminMode = "ADMIN".equalsIgnoreCase(parts[2].trim());
        } else {
            adminMode = false;
        }
    }

    private static void pause(Scanner scanner) {
        System.out.println();
        System.out.println("Naciśnij Enter, aby kontynuować...");
        scanner.nextLine();
    }
}
