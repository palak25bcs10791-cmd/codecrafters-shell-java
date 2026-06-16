import java.util.Scanner;

public class Main {
    public static void main(String[] args) throws Exception {
        Scanner scanner = new Scanner(System.in);

        while (true) {
            // Print prompt
            System.out.print("$ ");
            System.out.flush();

            // Stop if no more input
            if (!scanner.hasNextLine()) {
                break;
            }

            String input = scanner.nextLine().trim();

            // ✅ NEW: Handle exit command
            if (input.equals("exit") || input.startsWith("exit ")) {
                // Parse exit code if provided (e.g., "exit 0" or "exit 1")
                String[] parts = input.split(" ");
                int exitCode = 0;
                if (parts.length > 1) {
                    exitCode = Integer.parseInt(parts[1]);
                }
                System.exit(exitCode);
            }

            // Handle invalid commands
            if (!input.isEmpty()) {
                System.err.println(input + ": command not found");
            }
        }
    }
}