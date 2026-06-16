import java.io.File;
import java.util.Scanner;

public class Main {

    // All known builtin commands
    private static final String[] BUILTINS = {"echo", "exit", "type", "pwd", "cd"};

    public static void main(String[] args) throws Exception {
        Scanner scanner = new Scanner(System.in);

        while (true) {
            System.out.print("$ ");
            System.out.flush();

            if (!scanner.hasNextLine()) {
                break;
            }

            String input = scanner.nextLine().trim();

            // Handle exit
            if (input.equals("exit") || input.startsWith("exit ")) {
                String[] parts = input.split(" ");
                int exitCode = 0;
                if (parts.length > 1) {
                    exitCode = Integer.parseInt(parts[1]);
                }
                System.exit(exitCode);
            }

            // Handle echo
            if (input.startsWith("echo ")) {
                System.out.println(input.substring(5));
                continue;
            }
            if (input.equals("echo")) {
                System.out.println();
                continue;
            }

            // ✅ NEW: Handle type
            if (input.startsWith("type ")) {
                String commandToCheck = input.substring(5).trim();
                handleType(commandToCheck);
                continue;
            }

            // Unknown command
            if (!input.isEmpty()) {
                System.err.println(input + ": command not found");
            }
        }
    }

    // ✅ NEW: type helper method
    private static void handleType(String command) {
        // Step 1: Check if it's a builtin
        for (String builtin : BUILTINS) {
            if (builtin.equals(command)) {
                System.out.println(command + " is a shell builtin");
                return;
            }
        }

        // Step 2: Search for it in PATH directories
        String pathEnv = System.getenv("PATH");
        if (pathEnv != null) {
            for (String dir : pathEnv.split(":")) {
                File file = new File(dir, command);
                if