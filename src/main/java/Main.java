import java.util.Scanner;

public class Main {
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

            // ✅ NEW: Handle echo
            if (input.startsWith("echo ")) {
                // Take everything after "echo " (5 characters)
                String message = input.substring(5);
                System.out.println(message);
                continue;
            }
            if (input.equals("echo")) {
                // echo with no arguments just prints a blank line
                System.out.println();
                continue;
            }

            // Handle invalid commands
            if (!input.isEmpty()) {
                System.err.println(input + ": command not found");
            }
        }
    }
}