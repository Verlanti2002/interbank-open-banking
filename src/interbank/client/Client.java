
package interbank.client;

import interbank.interfaces.CoordinatorRemote;
import interbank.model.BankIntegrationResult;
import interbank.model.BankAccountInfo;
import interbank.model.LinkedAccountInfo;
import interbank.model.Transaction;
import interbank.model.TransactionResult;
import interbank.model.BankInfo;

import java.math.BigDecimal;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.RemoteException;

import java.sql.Timestamp;
import java.util.List;
import java.util.Scanner;
import java.util.UUID;
import java.io.Console;

// Represents the InterBank application client
public class Client {

    private static final String HOST = "127.0.0.1";
    private static final int PORT = 1099;
    private static final String SERVICE_NAME = "InterBankService";

    private static final Scanner scanner = new Scanner(System.in);

    public static void main(String[] args) {

        try {
            // Connect to the InterBank coordinator
            Registry registry = LocateRegistry.getRegistry(HOST, PORT);

            CoordinatorRemote coordinator = (CoordinatorRemote) registry.lookup(SERVICE_NAME);

            System.out.println("Welcome to InterBank!");

            showMainMenu(coordinator);

        } catch (Exception e) {
            System.out.println("Unable to connect to InterBank.");
            System.out.println(e.getMessage());
        }
    }

    // Displays the initial application menu
    private static void showMainMenu(CoordinatorRemote coordinator) throws RemoteException {

        boolean running = true;

        while (running) {

            System.out.println("\n========== InterBank ==========");
            System.out.println("1. Register");
            System.out.println("2. Login");
            System.out.println("0. Exit");
            System.out.print("Select an option: ");

            String choice = scanner.nextLine();

            switch (choice) {

                case "1":
                    register(coordinator);
                    break;

                case "2":
                    login(coordinator);
                    break;

                case "0":
                    System.out.println("Goodbye!");
                    running = false;
                    break;

                default:
                    System.out.println("Invalid option.");
                    break;
            }
        }
    }

    // Registers a new InterBank user
    private static void register(CoordinatorRemote coordinator) throws RemoteException {

        System.out.println("\n========== Registration ==========");

        System.out.print("Insert your email: ");
        String email = scanner.nextLine();

        String password = readPassword("Choose a password: ");

        try {
            coordinator.registerUser(email, password);

            System.out.println("Registration completed successfully!");
            System.out.println("\nPlease log in to continue.");

            login(coordinator);

        } catch (RemoteException e) {
            System.out.println("Registration failed.");
            System.out.println(e.getMessage());
        }
    }

    // Authenticates an existing InterBank user
    private static void login(CoordinatorRemote coordinator) throws RemoteException {

        System.out.println("\n========== Login ==========");

        System.out.print("Email: ");
        String email = scanner.nextLine();

        String password = readPassword("Password: ");

        try {
            UUID userId = coordinator.loginUser(email, password);

            if (userId == null) {
                System.out.println("Login failed.");
                return;
            }

            System.out.println("Login successful!");

            showDashboard(coordinator, userId);

        } catch (RemoteException e) {
            System.out.println("Login failed.");
            System.out.println(e.getMessage());
        }
    }

    // Reads a password from the terminal
    private static String readPassword(String prompt) {

        Console console = System.console();

        if (console != null) {
            char[] password = console.readPassword("%s", prompt);

            if (password == null) {
                return "";
            }

            String result = new String(password);

            java.util.Arrays.fill(password, '\0');

            return result;
        }

        System.out.print(prompt);
        return scanner.nextLine();
    }

    // Displays the dashboard after a successful login
    private static void showDashboard(CoordinatorRemote coordinator, UUID userId) throws RemoteException {

        boolean loggedIn = true;

        while (loggedIn) {

            System.out.println("\n========== InterBank Dashboard ==========");
            System.out.println("1. Integrate a bank");
            System.out.println("2. Manage accounts");
            System.out.println("0. Logout");
            System.out.print("Select an option: ");

            String choice = scanner.nextLine();

            switch (choice) {

                case "1":
                    integrateBank(coordinator, userId);
                    break;

                case "2":
                    manageAccounts(coordinator, userId);
                    break;

                case "0":
                    System.out.println("Logged out successfully.");
                    loggedIn = false;
                    break;

                default:
                    System.out.println("Invalid option.");
                    break;
            }
        }
    }

    // Handles the bank integration menu
    private static void integrateBank(CoordinatorRemote coordinator, UUID userId) throws RemoteException {

        System.out.println("\n========== Integrate a Bank ==========");

        try {
            List<BankInfo> banks = coordinator.getAvailableBanks(userId);

            if (banks.isEmpty()) {
                System.out.println("All available banks are already integrated.");
                return;
            }

            System.out.println("\nAvailable banks:");

            for (int i = 0; i < banks.size(); i++) {
                System.out.println((i + 1) + ". " + banks.get(i).getBankName());
            }

            System.out.println("0. Back");
            System.out.print("\nSelect a bank: ");

            String choice = scanner.nextLine();

            if (choice.equals("0")) {
                return;
            }

            int selectedBank;

            try {
                selectedBank = Integer.parseInt(choice);
            } catch (NumberFormatException e) {
                System.out.println("Invalid option.");
                return;
            }

            if (selectedBank < 1 || selectedBank > banks.size()) {
                System.out.println("Invalid option.");
                return;
            }

            String bankId = banks.get(selectedBank - 1).getBankId();

            System.out.println("\n========== Bank Authentication ==========");

            System.out.print("Client code: ");
            String clientCode = scanner.nextLine();

            String bankPassword = readPassword("Password: ");

            BankIntegrationResult result = coordinator.integrateBank(userId, bankId, clientCode, bankPassword);

            if (result == null || result.getAccounts() == null) {
                System.out.println("Bank integration failed.");
                return;
            }

            System.out.println("\nBank integration completed successfully!");

            List<BankAccountInfo> accounts = result.getAccounts();

            System.out.println("\nLinked bank accounts:");

            for (BankAccountInfo account : accounts) {

                System.out.println("--------------------------------");
                System.out.println("Bank: " + result.getBankName());
                System.out.println("Account ID: " + account.getAccountId());
                System.out.println("Owner: " + account.getOwner());
                System.out.println("IBAN: " + account.getIban());
                System.out.println("Currency: " + account.getCurrency());
                System.out.println("Opened at: " + account.getOpenedAt());
            }

            System.out.println("--------------------------------");

        } catch (RemoteException e) {
            System.out.println("\nBank integration failed.");
            System.out.println(e.getMessage());
        }
    }

    // Handles linked bank accounts
    private static void manageAccounts(CoordinatorRemote coordinator, UUID userId) {

        System.out.println("\n========== Manage Accounts ==========");

        try {
            List<LinkedAccountInfo> accounts = coordinator.getLinkedAccounts(userId);

            if (accounts.isEmpty()) {
                System.out.println("You have no linked bank accounts.");
                return;
            }

            System.out.println("\nYour linked accounts:");

            for (int i = 0; i < accounts.size(); i++) {

                LinkedAccountInfo account = accounts.get(i);

                System.out.println("\n" + (i + 1) + ". " + account.getBankName());
                System.out.println("   Owner: " + account.getOwner());
                System.out.println("   IBAN: " + account.getIban());
                System.out.println("   Currency: " + account.getCurrency());
                System.out.println("   Opened at: " + account.getOpenedAt());

                if (isConnectionExpired(account.getTokenExpiresAt())) {
                    System.out.println("   Status: Re-authentication required");
                } else {
                    System.out.println("   Status: Connected");
                }
            }

            System.out.println("\n0. Back");
            System.out.print("Select a bank account: ");

            String choice = scanner.nextLine();

            int selected;

            try {
                selected = Integer.parseInt(choice);
            } catch (NumberFormatException e) {
                System.out.println("Invalid option.");
                return;
            }

            if (selected == 0) {
                return;
            }

            if (selected < 1 || selected > accounts.size()) {
                System.out.println("Invalid account selection.");
                return;
            }

            LinkedAccountInfo selectedAccount = accounts.get(selected - 1);

            showAccountDetails(coordinator, userId, selectedAccount);

        } catch (RemoteException e) {
            System.out.println("Unable to retrieve bank accounts.");
            System.out.println(e.getMessage());
        }
    }

    // Checks whether a bank connection has expired
    private static boolean isConnectionExpired(Timestamp expirationDate) {

        return expirationDate == null || expirationDate.before(new Timestamp(System.currentTimeMillis()));
    }

    // Displays account details and available operations
    private static void showAccountDetails(CoordinatorRemote coordinator, UUID userId, LinkedAccountInfo account) {

        if (isConnectionExpired(account.getTokenExpiresAt())) {
            System.out.println("\nThis bank connection has expired.");
            System.out.println("Please integrate the bank again.");
            return;
        }

        boolean running = true;

        while (running) {

            System.out.println("\n========== Available Operations ==========");
            System.out.println("1. View balance");
            System.out.println("2. Deposit");
            System.out.println("3. Withdraw");
            System.out.println("4. Transaction history");
            System.out.println("5. Make a transfer");
            System.out.println("0. Back");

            System.out.print("\nSelect an operation: ");

            String choice = scanner.nextLine();

            switch (choice) {

                case "1":
                    viewBalance(coordinator, userId, account);
                    break;

                case "2":
                    deposit(coordinator, userId, account);
                    break;

                case "3":
                    withdraw(coordinator, userId, account);
                    break;

                case "4":
                    showTransactionHistory(coordinator, userId, account);
                    break;

                case "5":
                    transfer(coordinator, userId, account);
                    break;

                case "0":
                    running = false;
                    break;

                default:
                    System.out.println("Invalid option.");
                    break;
            }
        }
    }

    // Displays the current account balance
    private static void viewBalance(CoordinatorRemote coordinator, UUID userId, LinkedAccountInfo account) {

        System.out.println("\n========== Account Balance ==========");

        try {
            BigDecimal balance = coordinator.getBalance(userId, account.getLinkedAccountId());

            System.out.println("Bank Account ID: " + account.getLinkedAccountId());
            System.out.println("Balance: " + balance + " " + account.getCurrency());

        } catch (RemoteException e) {
            System.out.println("Unable to retrieve account balance.");
            System.out.println(e.getMessage());
        }
    }

    // Deposits money into the selected account
    private static void deposit(CoordinatorRemote coordinator, UUID userId, LinkedAccountInfo account) {

        System.out.println("\n========== Deposit ==========");

        BigDecimal amount = readAmount();

        if (amount == null) {
            return;
        }

        try {
            TransactionResult result = coordinator.deposit(
                    userId,
                    account.getLinkedAccountId(),
                    amount,
                    null
            );

            printTransactionResult(result, account.getCurrency());

        } catch (RemoteException e) {
            System.out.println("Deposit failed.");
            System.out.println(e.getMessage());
        }
    }

    // Withdraws money from the selected account
    private static void withdraw(CoordinatorRemote coordinator, UUID userId, LinkedAccountInfo account) {

        System.out.println("\n========== Withdrawal ==========");

        BigDecimal amount = readAmount();

        if (amount == null) {
            return;
        }

        try {
            TransactionResult result = coordinator.withdraw(
                    userId,
                    account.getLinkedAccountId(),
                    amount,
                    null
            );

            printTransactionResult(result, account.getCurrency());

        } catch (RemoteException e) {
            System.out.println("Withdrawal failed.");
            System.out.println(e.getMessage());
        }
    }

    // Transfers money from the selected account
    private static void transfer(CoordinatorRemote coordinator, UUID userId, LinkedAccountInfo account) {

        System.out.println("\n========== Bank Transfer ==========");

        System.out.print("Destination IBAN: ");
        String destinationIban = scanner.nextLine();

        BigDecimal amount = readAmount();

        if (amount == null) {
            return;
        }

        System.out.print("Description: ");
        String description = scanner.nextLine();

        try {
            TransactionResult result = coordinator.transfer(
                    userId,
                    account.getLinkedAccountId(),
                    destinationIban,
                    amount,
                    description
            );

            printTransactionResult(result, account.getCurrency());

        } catch (RemoteException e) {
            System.out.println("Transfer failed.");
            System.out.println(e.getMessage());
        }
    }

    // Retrieves and displays the account transaction history
    private static void showTransactionHistory(CoordinatorRemote coordinator, UUID userId, LinkedAccountInfo account) {

        System.out.println("\n========== Transaction History ==========");

        try {
            List<Transaction> transactions = coordinator.getTransactionHistory(userId, account.getLinkedAccountId());

            if (transactions.isEmpty()) {
                System.out.println("No transactions found.");
                return;
            }

            for (Transaction transaction : transactions) {

                System.out.println("\n--------------------------------");
                System.out.println("Transaction ID: " + transaction.getTransactionId());
                System.out.println("Type: " + transaction.getType());
                System.out.println("Amount: " + transaction.getAmount()
                        + " " + transaction.getCurrency());
                System.out.println("Status: " + transaction.getStatus());

                if (transaction.getCounterpartyIban() != null) {
                    System.out.println("Counterparty IBAN: " + transaction.getCounterpartyIban());
                }

                if (transaction.getDescription() != null) {
                    System.out.println("Description: " + transaction.getDescription());
                }

                System.out.println("Date: " + transaction.getCreatedAt());
                System.out.println("Reference ID: " + transaction.getReferenceId());
            }

            System.out.println("\n--------------------------------");
            System.out.println("Total transactions: " + transactions.size());

        } catch (RemoteException e) {
            System.out.println("Unable to retrieve transaction history.");
            System.out.println(e.getMessage());
        }
    }

    // Reads and validates a monetary amount
    private static BigDecimal readAmount() {

        System.out.print("Amount: ");

        String input = scanner.nextLine().trim().replace(',', '.');

        try {
            BigDecimal amount = new BigDecimal(input);

            if (amount.compareTo(BigDecimal.ZERO) <= 0
                    || amount.stripTrailingZeros().scale() > 2
                    || amount.precision() - amount.scale() > 17) {

                System.out.println("Invalid amount.");
                return null;
            }

            return amount;

        } catch (NumberFormatException e) {
            System.out.println("Invalid amount.");
            return null;
        }
    }

    // Displays the result of a banking transaction
    private static void printTransactionResult(TransactionResult result, String currency) {

        if (result == null) {
            System.out.println("No response received from the bank.");
            return;
        }

        if (result.isSuccessful()) {
            System.out.println(result.getMessage());
        } else {
            System.out.println("\nOperation failed.");
        }
    }
}
