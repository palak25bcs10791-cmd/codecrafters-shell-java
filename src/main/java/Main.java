import java.io.File;
import java.util.Scanner;

public class Main {

    // All builtin commands our shell knows about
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

            if (input.isEmpty()) {
                continue;
            }

            // Split into command + rest
            String[] parts = input.split("\\s+", 2);
            String command = parts[0];
            String rest = parts.length > 1 ? parts[1] : "";

            // Handle exit
            if (command.equals("exit")) {
                int code = rest.isEmpty() ? 0 : Integer.parseInt(rest.trim());
                System.exit(code);
            }

            // Handle echo
            if (command.equals("echo")) {
                System.out.println(rest);
                continue;
            }

            // ✅ Handle type
            if (command.equals("type")) {
                handleType(rest.trim());
                continue;
            }

            // Unknown command
            System.err.println(command + ": command not found");
        }
    }

    private static void handleType(String cmd) {
        // Check builtins first
        for (String b : BUILTINS) {
            if (b.equals(cmd)) {
                System.out.println(cmd + " is a shell builtin");
                return;
            }
        }

        // Search PATH
        String pathEnv = System.getenv("PATH");
        if (pathEnv != null) {
            for (String dir : pathEnv.split(":")) {
                File file = new File(dir, cmd);
                if (file.exists() && file.canExecute()) {
                    System.out.println(cmd + " is " + file.getAbsolutePath());
                    return;
                }
            }
        }

        // Not found
        System.out.println(cmd + ": not found");
    }
}