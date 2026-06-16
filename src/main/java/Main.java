import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class Main {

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

            // Split into: command | rest-of-arguments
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

            // Handle type
            if (command.equals("type")) {
                handleType(rest.trim());
                continue;
            }

            // ✅ NEW: Try to find and run as external program
            File executable = findInPath(command);
            if (executable != null) {
                // Build full command: [program_path, arg1, arg2, ...]
                List<String> cmdList = new ArrayList<>();
                cmdList.add(executable.getAbsolutePath());
                if (!rest.isEmpty()) {
                    for (String arg : rest.split("\\s+")) {
                        cmdList.add(arg);
                    }
                }

                ProcessBuilder pb = new ProcessBuilder(cmdList);
                pb.inheritIO(); // ← Makes program's output appear in our shell
                Process process = pb.start();
                process.waitFor(); // ← Wait for program to finish
                continue;
            }

            // Nothing worked — command not found
            System.err.println(command + ": command not found");
        }
    }

    private static void handleType(String cmd) {
        for (String b : BUILTINS) {
            if (b.equals(cmd)) {
                System.out.println(cmd + " is a shell builtin");
                return;
            }
        }
        File file = findInPath(cmd);
        if (file != null) {
            System.out.println(cmd + " is " + file.getAbsolutePath());
            return;
        }
        System.out.println(cmd + ": not found");
    }

    // ✅ NEW: Searches PATH for an executable, returns File if found or null
    private static File findInPath(String command) {
        String pathEnv = System.getenv("PATH");
        if (pathEnv == null) return null;
        for (String dir : pathEnv.split(":")) {
            File file = new File(dir, command);
            if (file.exists() && file.canExecute()) {
                return file;
            }
        }
        return null;
    }
}