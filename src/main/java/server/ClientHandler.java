package server;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;

public class ClientHandler implements Runnable {

    private static final Path LOG_PATH = Paths.get("logs", "bank-operations.log");
    private static final Lock logLock = new ReentrantLock(true);
    private final BankDatabase database;
    private final java.net.Socket clientSocket;
    private String loggedAccountNumber;
    private String loggedRole;

    public ClientHandler(BankDatabase database, java.net.Socket clientSocket) {
        this.database = database;
        this.clientSocket = clientSocket;
    }

    @Override
    public void run() {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(clientSocket.getInputStream(), StandardCharsets.UTF_8)); PrintWriter writer = new PrintWriter(clientSocket.getOutputStream(), true, StandardCharsets.UTF_8)) {
            writer.println("WELCOME|Server is ready");
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                String response = processCommand(line.trim());
                writer.println(response);
                if (response.startsWith("BYE")) {
                    break;
                }
            }
        } catch (IOException e) {
            System.err.println("Connection error: " + e.getMessage());
        } finally {
            try {
                clientSocket.close();
            } catch (IOException ignored) {
                ignored.printStackTrace();
            }
        }
    }

    private String processCommand(String commandLine) {
        String[] parts = commandLine.split("\\|", -1);
        String command = parts[0].toUpperCase();
        try {
            switch (command) {
                case "LOGIN":
                    return handleLogin(parts);
                case "BALANCE":
                    return handleBalance();
                case "DEPOSIT":
                    return handleDeposit(parts);
                case "WITHDRAW":
                    return handleWithdraw(parts);
                case "TRANSFER":
                    return handleTransfer(parts);
                case "LOGOUT":
                    return handleLogout();
                case "ADMIN_ADD":
                    return handleAdminAdd(parts);
                case "ADMIN_EDIT":
                    return handleAdminEdit(parts);
                case "ADMIN_REMOVE":
                    return handleAdminRemove(parts);
                case "LOGS":
                    return handleLogs();
                case "EXIT":
                    return "BYE|Goodbye";
                case "HELP":
                    return helpText();
                default:
                    return "ERROR|Nieznana komenda. Dostepne: LOGIN, BALANCE, DEPOSIT, WITHDRAW, TRANSFER, LOGOUT, HELP, EXIT";
            }
        } catch (IOException ex) {
            return "ERROR|Błąd serwera: " + ex.getMessage();
        }
    }

    private String handleLogin(String[] parts) {
        if (loggedAccountNumber != null) {
            return "ERROR|Już zalogowany";
        }
        if (parts.length != 3) {
            return "ERROR|LOGIN|login|password";
        }
        String login = parts[1].trim();
        String password = parts[2].trim();
        Optional<Account> account = database.authenticate(login, password);
        if (account.isEmpty()) {
            return "ERROR|Niepoprawny login lub hasło";
        }
        loggedAccountNumber = account.get().getAccountNumber();
        loggedRole = account.get().getRole();
        appendLog(String.format("LOGIN|%s|%s", loggedAccountNumber, loggedRole));
        return String.format("OK|Zalogowano jako %s %s|%s", account.get().getFirstName(), account.get().getLastName(), loggedRole);
    }

    private String handleBalance() {
        if (!isLoggedIn()) {
            return "ERROR|Brak zalogowania";
        }
        Optional<Account> account = database.getAccount(loggedAccountNumber);
        if (account.isEmpty()) {
            return "ERROR|Konto nie znalezione";
        }
        return String.format("OK|%s", account.get().getBalance().toPlainString());
    }

    private String handleDeposit(String[] parts) throws IOException {
        if (!isLoggedIn()) {
            return "ERROR|Brak zalogowania";
        }
        if (parts.length != 2) {
            return "ERROR|DEPOSIT|amount";
        }
        BigDecimal amount = parseAmount(parts[1]);
        if (amount == null) {
            return "ERROR|Niepoprawna kwota";
        }
        boolean success = database.deposit(loggedAccountNumber, amount);
        if (!success) {
            return "ERROR|Błąd przy wpłacie";
        }
        appendLog(String.format("DEPOSIT|%s|%s", loggedAccountNumber, amount.toPlainString()));
        return String.format("OK|Wpłacono %s", amount.toPlainString());
    }

    private String handleWithdraw(String[] parts) throws IOException {
        if (!isLoggedIn()) {
            return "ERROR|Brak zalogowania";
        }
        if (parts.length != 2) {
            return "ERROR|WITHDRAW|amount";
        }
        BigDecimal amount = parseAmount(parts[1]);
        if (amount == null) {
            return "ERROR|Niepoprawna kwota";
        }
        boolean success = database.withdraw(loggedAccountNumber, amount);
        if (!success) {
            return "ERROR|Brak środków lub niepoprawna kwota";
        }
        appendLog(String.format("WITHDRAW|%s|%s", loggedAccountNumber, amount.toPlainString()));
        return String.format("OK|Wypłacono %s", amount.toPlainString());
    }

    private String handleTransfer(String[] parts) throws IOException {
        if (!isLoggedIn()) {
            return "ERROR|Brak zalogowania";
        }
        if (parts.length != 3) {
            return "ERROR|TRANSFER|targetAccount|amount";
        }
        String targetAccount = parts[1].trim();
        BigDecimal amount = parseAmount(parts[2]);
        if (amount == null) {
            return "ERROR|Niepoprawna kwota";
        }
        if (targetAccount.isEmpty()) {
            return "ERROR|Brak numeru konta docelowego";
        }
        boolean success = database.transfer(loggedAccountNumber, targetAccount, amount);
        if (!success) {
            return "ERROR|Przelew nie powiódł się (sprawdź saldo lub numer konta)";
        }
        appendLog(String.format("TRANSFER|%s|%s|%s", loggedAccountNumber, targetAccount, amount.toPlainString()));
        return String.format("OK|Przelano %s na konto %s", amount.toPlainString(), targetAccount);
    }

    private String handleLogout() {
        if (!isLoggedIn()) {
            return "ERROR|Brak zalogowania";
        }
        appendLog(String.format("LOGOUT|%s", loggedAccountNumber));
        loggedAccountNumber = null;
        loggedRole = null;
        return "OK|Wylogowano";
    }

    private String handleAdminAdd(String[] parts) {
        if (!isAdmin()) {
            return "ERROR|Dostęp zabroniony";
        }
        if (parts.length != 6) {
            return "ERROR|ADMIN_ADD|firstName|lastName|pesel|password|initialBalance";
        }
        String firstName = parts[1].trim();
        String lastName = parts[2].trim();
        String pesel = parts[3].trim();
        String password = parts[4].trim();
        BigDecimal initialBalance = parseAmount(parts[5]);
        if (initialBalance == null) {
            return "ERROR|Niepoprawna kwota";
        }
        Account account = database.addAccount(firstName, lastName, pesel, password, initialBalance, "USER");
        appendLog(String.format("ADMIN_ADD|%s|%s", loggedAccountNumber, account.getAccountNumber()));
        return String.format("OK|Dodano konto %s|%s", account.getAccountNumber(), account.getFirstName());
    }

    private String handleAdminEdit(String[] parts) throws IOException {
        if (!isAdmin()) {
            return "ERROR|Dostęp zabroniony";
        }
        if (parts.length != 5) {
            return "ERROR|ADMIN_EDIT|accountNumber|firstName|lastName|pesel";
        }
        String accountNumber = parts[1].trim();
        String firstName = parts[2].trim();
        String lastName = parts[3].trim();
        String pesel = parts[4].trim();
        boolean success = database.editAccount(accountNumber, firstName, lastName, pesel);
        if (!success) {
            return "ERROR|Nie znaleziono konta";
        }
        appendLog(String.format("ADMIN_EDIT|%s|%s", loggedAccountNumber, accountNumber));
        return String.format("OK|Zaktualizowano konto %s", accountNumber);
    }

    private String handleAdminRemove(String[] parts) throws IOException {
        if (!isAdmin()) {
            return "ERROR|Dostęp zabroniony";
        }
        if (parts.length != 2) {
            return "ERROR|ADMIN_REMOVE|accountNumber";
        }
        String accountNumber = parts[1].trim();
        boolean success = database.removeAccount(accountNumber);
        if (!success) {
            return "ERROR|Nie znaleziono konta";
        }
        appendLog(String.format("ADMIN_REMOVE|%s|%s", loggedAccountNumber, accountNumber));
        return String.format("OK|Usunięto konto %s", accountNumber);
    }

    private String handleLogs() {
        if (!isAdmin()) {
            return "ERROR|Dostęp zabroniony";
        }
        if (Files.notExists(LOG_PATH)) {
            return "OK|Brak logów";
        }
        try {
            List<String> lines = Files.readAllLines(LOG_PATH, StandardCharsets.UTF_8);
            return "OK|" + String.join("\n", lines);
        } catch (IOException e) {
            return "ERROR|Nie można odczytać logów";
        }
    }

    private boolean isLoggedIn() {
        return loggedAccountNumber != null;
    }

    private boolean isAdmin() {
        return isLoggedIn() && "ADMIN".equalsIgnoreCase(loggedRole);
    }

    private BigDecimal parseAmount(String value) {
        try {
            BigDecimal amount = new BigDecimal(value).setScale(2, RoundingMode.HALF_UP);
            if (amount.compareTo(BigDecimal.ZERO) <= 0) {
                return null;
            }
            return amount;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void appendLog(String message) {
        String entry = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME) + "|" + message;
        logLock.lock();
        try {
            if (LOG_PATH.getParent() != null) {
                Files.createDirectories(LOG_PATH.getParent());
            }
            Files.write(LOG_PATH, List.of(entry), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ignored) {
        } finally {
            logLock.unlock();
        }
    }

    private String helpText() {
        return "OK|Dostępne komendy: LOGIN|login|password, BALANCE, DEPOSIT|amount, WITHDRAW|amount, TRANSFER|targetAccount|amount, LOGOUT, EXIT, HELP, ADMIN_ADD|firstName|lastName|pesel|password|initialBalance, ADMIN_EDIT|accountNumber|firstName|lastName|pesel, ADMIN_REMOVE|accountNumber, LOGS";
    }
}
