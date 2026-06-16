import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class Main {

    private static final String[] BUILTINS = {"echo", "exit", "type", "pwd", "cd"};

    // ✅ NEW: Track current working directory — pwd reads this, cd updates this
    private static String currentDir = System.getProperty("user.dir");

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

            // ✅ NEW: pwd - just print current directory
            if (command.equals("pwd")) {
                System.out.println(currentDir);
                continue;
            }

            // Run external program
            File executable = findInPath(command);
            if (executable != null) {
                List<String> cmdList = new ArrayList<>();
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
        if (pathEnv == null) return null;
        for (String dir : pathEnv.split(":")) {
            File file = new File(dir, command);
            if (file.exists() && file.canExecute()) return file;
        }
        return null;
    }
}