import java.io.File;
import java.io.IOException;
import java.util.Scanner;

public class Main {
    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);

        while (true) {
            System.out.print("$ ");
            if (!scanner.hasNextLine()) {
                break;
            }
            
            String input = scanner.nextLine().trim();
            if (input.isEmpty()) {
                continue;
            }

            // Split the input into command and arguments
            String[] tokens = input.split("\\s+");
            String command = tokens[0];

            // 1. Handle Builtin Commands
            if (command.equals("exit")) {
                break;
            } else if (command.equals("echo")) {
                handleEcho(tokens);
            } else if (command.equals("type")) {
                handleType(tokens);
            } 
            // 2. Handle External Programs
            else {
                handleExternalCommand(tokens);
            }
        }
        scanner.close();
    }

    /**
     * Reuses the PATH resolution logic to find and execute external programs.
     */
    private static void handleExternalCommand(String[] tokens) {
        String command = tokens[0];
        String executablePath = getPath(command);

        if (executablePath != null) {
            try {
                // ProcessBuilder takes the command and all its arguments as an array/list
                ProcessBuilder pb = new ProcessBuilder(tokens);
                
                // Crucial: Inherit standard input, output, and error streams 
                // so the program's output prints directly to your shell.
                pb.inheritIO(); 
                
                Process process = pb.start();
                process.waitFor(); // Wait for the external program to finish executing
            } catch (IOException | InterruptedException e) {
                System.out.println(command + ": command not found");
            }
        } else {
            System.out.println(command + ": command not found");
        }
    }

    /**
     * Helper to check if a command is an executable within the system PATH.
     */
    private static String getPath(String command) {
        String pathEnv = System.getenv("PATH");
        if (pathEnv == null) {
            return null;
        }

        // Split PATH using the OS-specific path separator (':' on Linux/macOS, ';' on Windows)
        String[] directories = pathEnv.split(File.pathSeparator);
        for (String dir : directories) {
            File file = new File(dir, command);
            if (file.exists() && file.canExecute()) {
                return file.getAbsolutePath();
            }
        }
        return null;
    }

    private static void handleEcho(String[] tokens) {
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i < tokens.length; i++) {
            sb.append(tokens[i]).append(" ");
        }
        System.out.println(sb.toString().trim());
    }

    private static void handleType(String[] tokens) {
        if (tokens.length < 2) return;
        String target = tokens[1];

        if (target.equals("exit") || target.equals("echo") || target.equals("type")) {
            System.out.println(target + " is a shell builtin");
        } else {
            String path = getPath(target);
            if (path != null) {
                System.out.println(target + " is " + path);
            } else {
                System.out.println(target + ": not found");
            }
        }
    }
}