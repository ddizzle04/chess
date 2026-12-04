package ui;

import client.ServerFacade;
import model.AuthData;

import java.io.IOException;
import java.net.ConnectException;
import java.util.Locale;
import java.util.Scanner;

public class ChessClient {
    private final ServerFacade facade;
    private AuthData auth;

    public ChessClient(int port) {
        facade = new ServerFacade(port);
    }

    public void run() {
        Scanner scanner = new Scanner(System.in);
        System.out.println("Welcome to Chess. Type help for commands.");

        while (true) {
            System.out.print(auth == null ? "[signed out] >>> " : "[signed in] >>> ");
            if (!scanner.hasNextLine()) {
                return;
            }

            String line = scanner.nextLine().trim();
            if (line.isEmpty()) {
                continue;
            }

            String[] words = line.split("\\s+");
            String command = words[0].toLowerCase(Locale.ROOT);

            if (command.equals("quit") && words.length == 1) {
                return;
            }

            try {
                if (auth == null) {
                    handleSignedOut(command, words);
                } else {
                    System.out.println("Type quit to exit.");
                }
            } catch (ConnectException e) {
                System.out.println("Could not connect to the chess server.");
            } catch (IOException e) {
                System.out.println(e.getMessage());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private void handleSignedOut(String command, String[] words)
            throws IOException, InterruptedException {
        switch (command) {
            case "help" -> {
                System.out.println("register <username> <password> <email>");
                System.out.println("login <username> <password>");
                System.out.println("quit");
            }
            case "register" -> {
                if (words.length != 4) {
                    System.out.println("Usage: register <username> <password> <email>");
                    return;
                }
                auth = facade.register(words[1], words[2], words[3]);
                System.out.println("Signed in as " + auth.username() + ".");
            }
            case "login" -> {
                if (words.length != 3) {
                    System.out.println("Usage: login <username> <password>");
                    return;
                }
                auth = facade.login(words[1], words[2]);
                System.out.println("Signed in as " + auth.username() + ".");
            }
            default -> System.out.println("Unknown command. Type help.");
        }
    }
}