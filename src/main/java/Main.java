import java.util.Scanner;

public class Main {
    public static void main(String[] args) throws Exception {
        Scanner scanner = new Scanner(System.in);

        while (true) {
            // Step 1: Print the prompt
            System.out.print("$ ");
            System.out.flush();

            // Step 2: If no more input (tester closed the program), stop
            if (!scanner.hasNextLine()) {
                break;
            }

            // Step 3: Read what the user typed
            String input = scanner.nextLine().trim();

            // Step 4: If they typed something, print the error
            if (!input.isEmpty()) {
                System.err.println(input + ": command not found");
            }

            // Step 5: Loop back to Step 1 automatically
        }
    }
}