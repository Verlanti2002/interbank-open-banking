package interbank.client;

import interbank.interfaces.CoordinatorRemote;
import interbank.model.BankAccountInfo;
import interbank.model.BankInfo;
import interbank.model.BankIntegrationResult;
import interbank.model.LinkedAccountInfo;
import interbank.model.Transaction;
import interbank.model.TransactionResult;

import java.io.Console;
import java.math.BigDecimal;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.sql.Timestamp;
import java.util.List;
import java.util.Scanner;
import java.util.UUID;

/**
 * Command-line client application for the InterBank Open Banking platform.
 * <p>
 * Allows users to register, authenticate, link external bank accounts, and
 * perform banking operations (balance checks, deposits, withdrawals, history,
 * and transfers) by communicating with the central coordinator via Java RMI.
 */
public class Client {

    private static final String HOST = "127.0.0.1";
    private static final int PORT = 1099;
    private static final String SERVICE_NAME = "InterBankService";

    private static final Scanner scanner = new Scanner(System.in);

    /**
     * Entry point of the InterBank CLI client.
     * Verifies that the central coordinator is reachable and opens the main menu.
     *
     * @param args command-line arguments (not used)
     */
    public static void main(String[] args) {

        try {
            // Check that the coordinator RMI service is up before showing the menu
            getCoordinator();

            System.out.println("Welcome to InterBank!");

            showMainMenu();

        } catch (Exception e) {
            System.out.println("Unable to connect to InterBank.");
            System.out.println(extractErrorMessage(e));
        }
    }

    /**
     * Looks up a fresh remote stub for the central coordinator from the RMI registry.
     * Performing a lookup per operation ensures automatic recovery if the coordinator restarts.
     *
     * @return a remote reference to {@link CoordinatorRemote}
     * @throws Exception if the registry or coordinator service cannot be reached
     */
    private static CoordinatorRemote getCoordinator() throws Exception {
        Registry registry = LocateRegistry.getRegistry(HOST, PORT);
        return (CoordinatorRemote) registry.lookup(SERVICE_NAME);
    }

    /**
     * Displays the initial unauthenticated menu (Register, Login, Exit).
     */
    private static void showMainMenu() {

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
                    register();
                    break;

                case "2":
                    login();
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

    /**
     * Prompts the user for username and password to create a new InterBank account,
     * then redirects directly to the login prompt on success.
     */
    private static void register() {

        System.out.println("\n========== Registration ==========");

        System.out.print("Choose a username: ");
        String username = scanner.nextLine();

        String password = readPassword("Choose a password: ");

        try {
            getCoordinator().registerUser(username, password);

            System.out.println("Registration completed successfully!");
            System.out.println("\nPlease log in to continue.");

            login();

        } catch (Exception e) {
            System.out.println("Registration failed.");
            System.out.println(extractErrorMessage(e));
        }
    }

    /**
     * Authenticates an existing InterBank user and opens their personal dashboard.
     */
    private static void login() {

        System.out.println("\n========== Login ==========");

        System.out.print("Username: ");
        String username = scanner.nextLine();

        String password = readPassword("Password: ");

        try {
            UUID userId = getCoordinator().loginUser(username, password);

            if (userId == null) {
                System.out.println("Login failed.");
                return;
            }

            System.out.println("Login successful!");

            showDashboard(userId);

        } catch (Exception e) {
            System.out.println("Login failed.");
            System.out.println(extractErrorMessage(e));
        }
    }

    /**
     * Reads a password securely without echoing characters when a real terminal console
     * is available, falling back to standard input inside IDEs.
     *
     * @param prompt the message printed before reading input
     * @return the entered password string
     */
    private static String readPassword(String prompt) {

        Console console = System.console();

        if (console != null) {
            char[] password = console.readPassword("%s", prompt);

            if (password == null) {
                return "";
            }

            String result = new String(password);

            // Overwrite the character array in memory for security
            java.util.Arrays.fill(password, '\0');

            return result;
        }

        // Fallback when running inside an IDE console where System.console() is null
        System.out.print(prompt);
        return scanner.nextLine();
    }

    /**
     * Displays the authenticated user dashboard to link new banks or manage existing accounts.
     *
     * @param userId the unique identifier of the logged-in InterBank user
     */
    private static void showDashboard(UUID userId) {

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
                    integrateBank(userId);
                    break;

                case "2":
                    manageAccounts(userId);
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

    /**
     * Lists available banks not yet linked by the user, collects their bank credentials,
     * and imports their external accounts into InterBank.
     *
     * @param userId the unique identifier of the logged-in user
     */
    private static void integrateBank(UUID userId) {

        System.out.println("\n========== Integrate a Bank ==========");

        try {
            List<BankInfo> banks = getCoordinator().getAvailableBanks(userId);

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

            // Authenticate with the remote bank via the coordinator and store linked accounts
            BankIntegrationResult result = getCoordinator().integrateBank(userId, bankId, clientCode, bankPassword);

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

        } catch (Exception e) {
            System.out.println("\nBank integration failed.");
            System.out.println(extractErrorMessage(e));
        }
    }

    /**
     * Displays all bank accounts linked to the user along with token validity
     * and live bank server reachability status, allowing the user to select one.
     *
     * @param userId the unique identifier of the logged-in user
     */
    private static void manageAccounts(UUID userId) {

        System.out.println("\n========== Manage Accounts ==========");

        try {
            List<LinkedAccountInfo> accounts = getCoordinator().getLinkedAccounts(userId);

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

                // Check whether the stored bank access token is still valid
                if (isConnectionExpired(account.getTokenExpiresAt())) {
                    System.out.println("   Bank connection: Re-authentication required");
                } else {
                    System.out.println("   Bank connection: Connected");
                }

                // Ping the remote bank server through the coordinator to show live status
                try {
                    getCoordinator().isBankOnline(userId, account.getLinkedAccountId());
                    System.out.println("   Bank server: Online");
                } catch (Exception e) {
                    System.out.println("   Bank server: Offline");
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

            // Prevent opening the operations menu if the bank server is currently down
            try {
                if (!getCoordinator().isBankOnline(userId, selectedAccount.getLinkedAccountId())) {
                    System.out.println("\nThe selected bank is currently unavailable.\nPlease try again later.");
                    return;
                }
            } catch (Exception e) {
                System.out.println("\nThe selected bank is currently unavailable.\nPlease try again later.");
                return;
            }

            showAccountDetails(userId, selectedAccount);

        } catch (Exception e) {
            System.out.println("Unable to retrieve bank accounts.");
            System.out.println(extractErrorMessage(e));
        }
    }

    /**
     * Checks whether a bank access token expiration timestamp is null or in the past.
     *
     * @param expirationDate the token expiration timestamp
     * @return {@code true} if the connection has expired, {@code false} otherwise
     */
    private static boolean isConnectionExpired(Timestamp expirationDate) {
        return expirationDate == null || expirationDate.before(new Timestamp(System.currentTimeMillis()));
    }

    /**
     * Displays the banking operations menu for a specific linked account.
     *
     * @param userId  the unique identifier of the logged-in user
     * @param account the selected linked bank account
     */
    private static void showAccountDetails(UUID userId, LinkedAccountInfo account) {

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
                    viewBalance(userId, account);
                    break;

                case "2":
                    deposit(userId, account);
                    break;

                case "3":
                    withdraw(userId, account);
                    break;

                case "4":
                    showTransactionHistory(userId, account);
                    break;

                case "5":
                    transfer(userId, account);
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

    /**
     * Fetches and prints the live balance of the selected bank account.
     *
     * @param userId  the unique identifier of the logged-in user
     * @param account the selected linked bank account
     */
    private static void viewBalance(UUID userId, LinkedAccountInfo account) {

        System.out.println("\n========== Account Balance ==========");

        try {
            BigDecimal balance = getCoordinator().getBalance(userId, account.getLinkedAccountId());

            System.out.println("Bank Account ID: " + account.getLinkedAccountId());
            System.out.println("Balance: " + balance + " " + account.getCurrency());

        } catch (Exception e) {
            System.out.println("Unable to retrieve account balance.");
            System.out.println(extractErrorMessage(e));
        }
    }

    /**
     * Prompts for an amount and deposits funds into the selected bank account.
     *
     * @param userId  the unique identifier of the logged-in user
     * @param account the selected linked bank account
     */
    private static void deposit(UUID userId, LinkedAccountInfo account) {

        System.out.println("\n========== Deposit ==========");

        BigDecimal amount = readAmount();

        if (amount == null) {
            return;
        }

        try {
            TransactionResult result = getCoordinator().deposit(
                    userId,
                    account.getLinkedAccountId(),
                    amount,
                    null
            );

            printTransactionResult(result, account.getCurrency());

        } catch (Exception e) {
            System.out.println("Deposit failed.");
            System.out.println(extractErrorMessage(e));
        }
    }

    /**
     * Prompts for an amount and withdraws funds from the selected bank account.
     *
     * @param userId  the unique identifier of the logged-in user
     * @param account the selected linked bank account
     */
    private static void withdraw(UUID userId, LinkedAccountInfo account) {

        System.out.println("\n========== Withdrawal ==========");

        BigDecimal amount = readAmount();

        if (amount == null) {
            return;
        }

        try {
            TransactionResult result = getCoordinator().withdraw(
                    userId,
                    account.getLinkedAccountId(),
                    amount,
                    null
            );

            printTransactionResult(result, account.getCurrency());

        } catch (Exception e) {
            System.out.println("Withdrawal failed.");
            System.out.println(extractErrorMessage(e));
        }
    }

    /**
     * Prompts for destination IBAN, amount, and description to execute
     * an intra-bank or interbank transfer.
     *
     * @param userId  the unique identifier of the logged-in user
     * @param account the source linked bank account
     */
    private static void transfer(UUID userId, LinkedAccountInfo account) {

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
            TransactionResult result = getCoordinator().transfer(
                    userId,
                    account.getLinkedAccountId(),
                    destinationIban,
                    amount,
                    description
            );

            printTransactionResult(result, account.getCurrency());

        } catch (Exception e) {
            System.out.println("Transfer failed.");
            System.out.println(extractErrorMessage(e));
        }
    }

    /**
     * Fetches and displays the chronological list of transactions for the selected account.
     *
     * @param userId  the unique identifier of the logged-in user
     * @param account the selected linked bank account
     */
    private static void showTransactionHistory(UUID userId, LinkedAccountInfo account) {

        System.out.println("\n========== Transaction History ==========");

        try {
            List<Transaction> transactions = getCoordinator().getTransactionHistory(userId, account.getLinkedAccountId());

            if (transactions.isEmpty()) {
                System.out.println("No transactions found.");
                return;
            }

            for (Transaction transaction : transactions) {

                System.out.println("\n--------------------------------");
                System.out.println("Transaction ID: " + transaction.getTransactionId());
                System.out.println("Type: " + transaction.getType());
                System.out.println("Amount: " + transaction.getAmount() + " " + transaction.getCurrency());
                System.out.println("Status: " + transaction.getStatus());

                if (transaction.getCounterpartyIban() != null) {
                    System.out.println("Counterparty IBAN: " + transaction.getCounterpartyIban());
                }

                if (transaction.getDescription() != null) {
                    System.out.println("Description: " + transaction.getDescription());
                }

                System.out.println("Date: " + transaction.getCreatedAt());

                if (transaction.getReferenceId() != null) {
                    System.out.println("Reference ID: " + transaction.getReferenceId());
                }
            }

            System.out.println("\n--------------------------------");
            System.out.println("Total transactions: " + transactions.size());

        } catch (Exception e) {
            System.out.println("Unable to retrieve transaction history.");
            System.out.println(extractErrorMessage(e));
        }
    }

    /**
     * Reads a monetary amount from standard input, normalizes commas to dots,
     * and checks that it is positive with at most two decimal places.
     *
     * @return a validated {@link BigDecimal}, or {@code null} if input is invalid
     */
    private static BigDecimal readAmount() {

        System.out.print("Amount: ");

        // Allow both comma and dot decimal separators
        String input = scanner.nextLine().trim().replace(',', '.');

        try {
            BigDecimal amount = new BigDecimal(input);

            // Check positive value, max 2 decimal places, and max 17 integer digits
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

    /**
     * Prints the outcome message of a completed or rejected banking transaction.
     *
     * @param result   the transaction result returned by the coordinator
     * @param currency the account currency code
     */
    private static void printTransactionResult(TransactionResult result, String currency) {

        if (result == null) {
            System.out.println("No response received from the bank.");
            return;
        }

        if (result.isSuccessful()) {
            System.out.println(result.getMessage());
        } else {
            System.out.println("\nOperation failed.");
            System.out.println(result.getMessage());
        }
    }

    /**
     * Unwraps nested RMI {@code ServerException} wrappers to extract the root cause
     * message, returning a clean message suitable for end users.
     *
     * @param e the caught exception
     * @return a human-readable error description
     */
    private static String extractErrorMessage(Exception e) {
        // Walk down the cause chain to find the original exception thrown by the server
        Throwable cause = e;
        while (cause.getCause() != null) {
            cause = cause.getCause();
        }

        // Replace low-level network exceptions with a friendly message
        if (cause instanceof java.rmi.ConnectException
                || cause instanceof java.rmi.NoSuchObjectException
                || cause instanceof java.io.EOFException) {
            return "Unable to reach the InterBank server. Please try again later.";
        }

        String msg = cause.getMessage();
        return (msg != null && !msg.isBlank()) ? msg : "An unexpected error occurred.";
    }
}