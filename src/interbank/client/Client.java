
package interbank.client;

import interbank.interfaces.CoordinatorRemote;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.RemoteException;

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

            System.out.println("Connected to InterBank!");

            // Display the initial menu
            showMainMenu(coordinator);

        } catch (Exception e) {
            System.out.println("Unable to connect to InterBank.");
            System.out.println("Error: " + e.getMessage());
        }
    }

    // Displays the initial application menu
    private static void showMainMenu(CoordinatorRemote coordinator)
            throws RemoteException {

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
                    UUID userId = login(coordinator);

                    if (userId != null) {
                        showDashboard(coordinator, userId);
                    }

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

        System.out.print("Choose a username: ");
        String username = scanner.nextLine();

        String password = readPassword("Choose a password: ");

        try {
            coordinator.registerUser(username, password);

            System.out.println("Registration completed successfully!");

            System.out.println("\nPlease log in to continua.");

            login(coordinator);

        } catch (RemoteException e) {
            System.out.println("Registration failed.");
            System.out.println("Error: " + e.getMessage());
        }
    }

    // Authenticates an existing InterBank user
    private static UUID login(CoordinatorRemote coordinator) throws RemoteException {

        System.out.println("\n========== Login ==========");

        System.out.print("Username: ");
        String username = scanner.nextLine();

        String password = readPassword("Password: ");

        try {
            UUID userId = coordinator.loginUser(username, password);

            System.out.println("Login successful!");
            System.out.println("Welcome back to InterBank!");

            return userId;

        } catch (RemoteException e) {
            System.out.println("Login failed.");
            System.out.println("Error: " + e.getMessage());

            return null;
        }
    }

    private static String readPassword(String prompt) {

        Console console = System.console();

        if (console == null) {
            throw new IllegalStateException("Console is not available");
        }

        char[] password = console.readPassword("%s", prompt);

        if (password == null) {
            return "";
        }

        String result = new String(password);

        java.util.Arrays.fill(password, '\0');

        return result;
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

    }

    // Handles linked bank accounts
    private static void manageAccounts(CoordinatorRemote coordinator, UUID userId) throws RemoteException {

        System.out.println("\n========== Manage Accounts ==========");

    }
}
