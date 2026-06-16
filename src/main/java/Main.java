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

            if (!scanner.hasNextLine()) break;

            String input = scanner.nextLine().trim();
            if (input.isEmpty()) continue;

            String[] parts = input.split("\\s+", 2);
            String command = parts[0];
            String rest = parts.length > 1 ? parts[1] : "";

            if (command.equals("exit")) {
                int code = rest.isEmpty() ? 0 : Integer.parseInt(rest.trim());
                System.exit(code);
            }

            if (command.equals("echo")) {
                System.out.println(rest);
                continue;
            }

            if (command.equals("type")) {
                handleType(rest.trim());
                continue;
            }

            // Check if it exists in PATH
            File executable = findInPath(command);
            if (executable != null) {
                List<String> cmdList = new ArrayList<>();

                // ✅ THE FIX: Use "command" name NOT full path
                // So argv[0] = "custom_exe_6125" not "/tmp/rat/custom_exe_6125"
                cmdList.add(command);

                if (!rest.isEmpty()) {
                    for (String arg : rest.trim().split("\\s+")) {
                        if (!arg.isEmpty()) cmdList.add(arg);
                    }
                }

                ProcessBuilder pb = new ProcessBuilder(cmdList);
                pb.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                pb.redirectError(ProcessBuilder.Redirect.INHERIT);
                Process process = pb.start();
                process.getOutputStream().close();
                process.waitFor();
                continue;
            }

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

    private static File findInPath(String command) {
        String pathEnv = System.getenv("PATH");