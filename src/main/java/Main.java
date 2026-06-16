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

            List<String> tokens = parseInput(input);
            if (tokens.isEmpty()) continue;

            String command = tokens.get(0);
            List<String> cmdArgs = tokens.subList(1, tokens.size());

            if (command.equals("exit")) {
                int code = cmdArgs.isEmpty() ? 0 : Integer.parseInt(cmdArgs.get(0));
                System.exit(code);
            }

            if (command.equals("echo")) {
                System.out.println(String.join(" ", cmdArgs));
                continue;
            }

            if (command.equals("type")) {
                if (!cmdArgs.isEmpty()) handleType(cmdArgs.get(0));
                continue;
            }

            if (command.equals("pwd")) {
                System.out.println(currentDir);
                continue;
            }

            if (command.equals("cd")) {
                String target = cmdArgs.isEmpty() ? "~" : cmdArgs.get(0);

                if (target.equals("~") || target.isEmpty()) {
                    String home = System.getenv("HOME");
                    if (home == null) home = System.getProperty("user.home");
                    currentDir = home;
                    continue;
                }

                if (target.startsWith("~/")) {
                    String home = System.getenv("HOME");
                    if (home == null) home = System.getProperty("user.home");
                    target = home + target.substring(1);
                }

                File dir = target.startsWith("/")
                        ? new File(target)
                        : new File(currentDir, target);

                if (dir.exists() && dir.isDirectory()) {
                    currentDir = dir.getCanonicalPath();
                } else {
                    System.err.println("cd: " + cmdArgs.get(0) + ": No such file or directory");
                }
                continue;
            }

            File executable = findInPath(command);
            if (executable != null) {
                List<String> cmdList = new ArrayList<>();
                cmdList.add(command);
                cmdList.addAll(cmdArgs);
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

    private static List<String> parseInput(String input) {
        List<String> tokens = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        int i = 0;

        while (i < input.length()) {
            char c = input.charAt(i);

            if (c == '\\') {
                // Backslash OUTSIDE quotes: always escapes next character
                i++;
                if (i < input.length()) {
                    current.append(input.charAt(i));
                    i++;
                }

            } else if (c == '\'') {
                // Single quote: everything literal until next '
                i++;
                while (i < input.length() && input.charAt(i) != '\'') {
                    current.append(input.charAt(i));
                    i++;
                }
                if (i < input.length()) i++;

            } else if (c == '"') {
                // ✅ UPDATED: Double quote with smart backslash handling
                i++;
                while (i < input.length() && input.charAt(i) != '"') {
                    if (input.charAt(i) == '\\' && i + 1 < input.length()) {
                        char next = input.charAt(i + 1);
                        if (next == '"' || next == '\\' || next == '$' || next == '`') {
                            // ✅ These are valid escapes inside double quotes
                            // Consume the \ and add the next char literally
                            current.append(next);
                            i += 2;
                        } else {
                            // ✅ Any other \X inside double quotes → keep the \ literally
                            current.append('\\');
                            i++;
                        }
                    } else {
                        current.append(input.charAt(i));
                        i++;
                    }
                }
                if (i < input.length()) i++; // skip closing "

            } else if (c == ' ' || c == '\t') {
                if (current.length() > 0) {
                    tokens.add(current.toString());
                    current = new StringBuilder();
                }
                i++;

            } else {
                current.append(c);
                i++;
            }
        }

        if (current.length() > 0) {
            tokens.add(current.toString());
        }

        return tokens;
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