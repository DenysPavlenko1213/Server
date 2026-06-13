package server;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

public class BankDatabase {
    private final Path databasePath;
    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock(true);
    private final Map<String, Account> accountsByNumber = new HashMap<>();
    private final Map<String, Account> accountsByPesel = new HashMap<>();

    public BankDatabase(Path databasePath) throws IOException {
        this.databasePath = databasePath;
        loadDatabase();
    }

    private void loadDatabase() throws IOException {
        Lock writeLock = lock.writeLock();
        writeLock.lock();
        try {
            accountsByNumber.clear();
            accountsByPesel.clear();
            if (Files.notExists(databasePath)) {
                Files.createDirectories(databasePath.getParent() == null ? Paths.get(".") : databasePath.getParent());
                createDefaultAccounts();
                saveDatabase();
                return;
            }
            List<String> lines = Files.readAllLines(databasePath, StandardCharsets.UTF_8);
            for (String line : lines) {
                if (line.isBlank()) {
                    continue;
                }
                try {
                    Account account = Account.fromRecord(line.trim());
                    accountsByNumber.put(account.getAccountNumber(), account);
                    accountsByPesel.put(account.getPesel(), account);
                } catch (IllegalArgumentException ignored) {
                }
            }
        } finally {
            writeLock.unlock();
        }
    }

    private void createDefaultAccounts() {
        addAccount("Admin", "Bank", "00000000000", "admin123", BigDecimal.ZERO, "ADMIN");
        addAccount("Jan", "Kowalski", "83010212345", "password123", new BigDecimal("2500.00"), "USER");
        addAccount("Anna", "Nowak", "90031554321", "secret321", new BigDecimal("1200.00"), "USER");
        addAccount("Marek", "Zalewski", "95071298765", "bankpass", new BigDecimal("3800.00"), "USER");
    }

    public Optional<Account> authenticate(String login, String password) {
        Lock readLock = lock.readLock();
        readLock.lock();
        try {
            String passwordHash = hashPassword(password);
            if (accountsByNumber.containsKey(login)) {
                Account account = accountsByNumber.get(login);
                if (account.getPasswordHash().equals(passwordHash)) {
                    return Optional.of(account);
                }
            }
            if (accountsByPesel.containsKey(login)) {
                Account account = accountsByPesel.get(login);
                if (account.getPasswordHash().equals(passwordHash)) {
                    return Optional.of(account);
                }
            }
            return Optional.empty();
        } finally {
            readLock.unlock();
        }
    }

    public Optional<Account> getAccount(String accountNumber) {
        Lock readLock = lock.readLock();
        readLock.lock();
        try {
            return Optional.ofNullable(accountsByNumber.get(accountNumber));
        } finally {
            readLock.unlock();
        }
    }

    public boolean deposit(String accountNumber, BigDecimal amount) throws IOException {
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            return false;
        }
        Lock writeLock = lock.writeLock();
        writeLock.lock();
        try {
            Account account = accountsByNumber.get(accountNumber);
            if (account == null) {
                return false;
            }
            account.deposit(amount);
            saveDatabase();
            return true;
        } finally {
            writeLock.unlock();
        }
    }

    public boolean withdraw(String accountNumber, BigDecimal amount) throws IOException {
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            return false;
        }
        Lock writeLock = lock.writeLock();
        writeLock.lock();
        try {
            Account account = accountsByNumber.get(accountNumber);
            if (account == null) {
                return false;
            }
            if (!account.withdraw(amount)) {
                return false;
            }
            saveDatabase();
            return true;
        } finally {
            writeLock.unlock();
        }
    }

    public boolean transfer(String sourceAccount, String targetAccount, BigDecimal amount) throws IOException {
        if (amount.compareTo(BigDecimal.ZERO) <= 0 || sourceAccount.equals(targetAccount)) {
            return false;
        }
        Lock writeLock = lock.writeLock();
        writeLock.lock();
        try {
            Account source = accountsByNumber.get(sourceAccount);
            Account target = accountsByNumber.get(targetAccount);
            if (source == null || target == null) {
                return false;
            }
            if (!source.withdraw(amount)) {
                return false;
            }
            target.deposit(amount);
            saveDatabase();
            return true;
        } finally {
            writeLock.unlock();
        }
    }

    public Account addAccount(String firstName, String lastName, String pesel, String password, BigDecimal initialBalance, String role) {
        Lock writeLock = lock.writeLock();
        writeLock.lock();
        try {
            String accountNumber = generateUniqueAccountNumber();
            String passwordHash = hashPassword(password);
            Account account = new Account(accountNumber, passwordHash, role, firstName, lastName, pesel, initialBalance);
            accountsByNumber.put(accountNumber, account);
            accountsByPesel.put(pesel, account);
            try {
                saveDatabase();
            } catch (IOException e) {
                throw new RuntimeException("Unable to save database", e);
            }
            return account;
        } finally {
            writeLock.unlock();
        }
    }

    public boolean editAccount(String accountNumber, String firstName, String lastName, String pesel) throws IOException {
        Lock writeLock = lock.writeLock();
        writeLock.lock();
        try {
            Account account = accountsByNumber.get(accountNumber);
            if (account == null) {
                return false;
            }
            accountsByPesel.remove(account.getPesel());
            account.setFirstName(firstName);
            account.setLastName(lastName);
            account.setPesel(pesel);
            accountsByPesel.put(pesel, account);
            saveDatabase();
            return true;
        } finally {
            writeLock.unlock();
        }
    }

    public boolean removeAccount(String accountNumber) throws IOException {
        Lock writeLock = lock.writeLock();
        writeLock.lock();
        try {
            Account account = accountsByNumber.remove(accountNumber);
            if (account == null) {
                return false;
            }
            accountsByPesel.remove(account.getPesel());
            saveDatabase();
            return true;
        } finally {
            writeLock.unlock();
        }
    }

    private void saveDatabase() throws IOException {
        List<String> lines = new ArrayList<>();
        for (Account account : accountsByNumber.values()) {
            lines.add(account.toRecord());
        }
        Files.write(databasePath, lines, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING);
    }

    private String generateUniqueAccountNumber() {
        Random random = new Random();
        String number;
        do {
            StringBuilder builder = new StringBuilder();
            builder.append(random.nextInt(9) + 1);
            for (int i = 0; i < 9; i++) {
                builder.append(random.nextInt(10));
            }
            number = builder.toString();
        } while (accountsByNumber.containsKey(number));
        return number;
    }

    public static String hashPassword(String password) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(password.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder();
            for (byte b : hash) {
                builder.append(String.format("%02x", b));
            }
            return builder.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
