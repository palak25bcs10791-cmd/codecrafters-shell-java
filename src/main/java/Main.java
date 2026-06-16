import java.util.Scanner;

public class Main {
    public static void main(String[] args) throws Exception {
        // Print the prompt (kept from Stage 1)
        System.out.print("$ ");
        System.out.flush();

        // Read what the user typed
        Scanner scanner = new Scanner(System.in);
        String input = scanner.nextLine().trim();

        // Print error to stderr (error stream - correct Unix behavior)
        System.err.println(input + ": command not found");
    }
}