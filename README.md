# Sieciowy System Bankowy

Prosty projekt klient-serwer do obsługi kont bankowych przez gniazda TCP.

## Struktura

- `src/main/java/server/Server.java` - serwer bankowy
- `src/main/java/server/BankDatabase.java` - trwała baza kont w pliku
- `src/main/java/server/ClientHandler.java` - obsługa zapytań klientów
- `src/main/java/server/ClientApp.java` - terminalowy klient do komunikacji z serwerem
- `src/main/java/server/Account.java` - model konta bankowego

## Kompilacja
```powershell
javac -d target\classes src\main\java\server\*.java
```

## Uruchomienie serwera

Domyślnie serwer nasłuchuje na porcie `12345`.

```powershell
java -cp target\classes server.Server
```

Można podać port jako argument:

```powershell
java -cp target\classes server.Server 23456
```

Po uruchomieniu serwer utworzy plik `bank-db.txt` ze wstępnymi kontami, jeśli nie istnieje.

## Uruchomienie klienta

```powershell
java -cp target\classes server.ClientApp
```

Można podać host i port:

```powershell
java -cp target\classes server.ClientApp localhost 12345
```

## Domyślny użytkownik administratora

- login: `00000000000`
- hasło: `admin123`

## Dostępne komendy klienta

- `LOGIN` - zaloguj się
- `BALANCE` - sprawdź saldo
- `DEPOSIT` - wpłać środki
- `WITHDRAW` - wypłać środki
- `TRANSFER` - przelej środki
- `LOGOUT` - wyloguj się
- `HELP` - wyświetl pomoc
- `EXIT` - zakończ klienta

## Dodatkowe komendy administratora

- `ADMIN_ADD` - dodaj konto
- `ADMIN_EDIT` - edytuj konto
- `ADMIN_REMOVE` - usuń konto
- `LOGS` - wyświetl logi operacji

## Pliki danych

- `bank-db.txt` - baza kont
- `logs/bank-operations.log` - logi operacji
