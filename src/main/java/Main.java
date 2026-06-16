import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class Main {

    private static final String[] BUILTINS = {"echo", "exit", "type", "pwd", "cd"};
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

            if (command.equals("pwd")) {
                System.out.println(currentDir);
                continue;
            }

            // ✅ NEW: cd — handles absolute, relative, and ~ all at once
            if (command.equals("cd")) {
                String target = rest.trim();

                // Case 1: cd ~ or just cd → go to home directory
                if (target.equals("~") || target.isEmpty()) {
                    String home = System.getenv("HOME");
                    if (home == null) home = System.getProperty("user.home");
                    currentDir = home;
                    continue;
                }

                // Case 2: cd ~/something → expand ~ to home
                if (target.startsWith("~/")) {
                    String home = System.getenv("HOME");
                    if (home == null) home = System.getProperty("user.home");
                    target = home + target.substring(1); // replace ~ with home path
                }

                // Case 3: Absolute path starts with /
                // Case 4: Relative path — resolve against currentDir
                File dir = target.startsWith("/")
                        ? new File(target)
                        : new File(currentDir, target);

                if (dir.exists() && dir.isDirectory()) {
                    currentDir = dir.getCanonicalPath(); // resolves ../ and ./ cleanly
                } else {
                    System.err.println("cd: " + rest.trim() + ": No such file or directory");
                }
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