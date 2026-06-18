import java.io.*;
import java.nio.file.*;
import java.util.*;

public class Main {

    static final Set<String> BUILTINS = Set.of("echo", "exit", "type", "pwd", "cd");

    public static void main(String[] args) throws Exception {
        BufferedReader reader = new BufferedReader(new InputStreamReader(System.in));

        while (true) {
            System.out.print("$ ");
            System.out.flush();

            String line = reader.readLine();
            if (line == null) break;
            line = line.trim();
            if (line.isEmpty()) continue;

            // Check if line contains a pipe
            if (line.contains("|")) {
                executePipeline(line);
            } else {
                executeCommand(line, null, System.out);
            }
        }
    }

    // Split pipeline segments respecting quotes
    static List<String> splitPipe(String line) {
        List<String> segments = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inSingle = false, inDouble = false;

        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '\'' && !inDouble) { inSingle = !inSingle; current.append(c); }
            else if (c == '"' && !inSingle) { inDouble = !inDouble; current.append(c); }
            else if (c == '|' && !inSingle && !inDouble) {
                segments.add(current.toString().trim());
                current = new StringBuilder();
            } else {
                current.append(c);
            }
        }
        segments.add(current.toString().trim());
        return segments;
    }

    static void executePipeline(String line) throws Exception {
        List<String> segments = splitPipe(line);
        int n = segments.size();

        // We build a chain: each segment's output feeds the next segment's input.
        // We run all external processes first, embedding built-ins inline.

        // Strategy:
        // - Walk through segments.
        // - For adjacent external commands, use ProcessBuilder pipes.
        // - When a built-in appears, handle it by capturing/feeding streams manually.

        // Simple approach: execute left-to-right, carrying a byte[] buffer as "current stdin"
        // Start with null (inherit system stdin for first segment if it's a builtin,
        // or use process for external).

        byte[] currentInput = null; // null means read from real stdin

        for (int i = 0; i < n; i++) {
            String seg = segments.get(i);
            boolean isLast = (i == n - 1);

            List<String> tokens = tokenize(seg);
            if (tokens.isEmpty()) continue;

            String cmd = tokens.get(0);
            boolean isBuiltin = BUILTINS.contains(cmd);

            if (isBuiltin) {
                // Capture output into a buffer (unless it's the last segment)
                if (isLast) {
                    // Write directly to stdout
                    PrintStream inputStream = currentInput == null ? null :
                            new PrintStream(new ByteArrayOutputStream()); // won't be used
                    InputStream inStream = currentInput == null ? System.in :
                            new ByteArrayInputStream(currentInput);
                    executeBuiltin(tokens, inStream, System.out);
                } else {
                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    PrintStream ps = new PrintStream(baos);
                    InputStream inStream = currentInput == null ? System.in :
                            new ByteArrayInputStream(currentInput);
                    executeBuiltin(tokens, inStream, ps);
                    ps.flush();
                    currentInput = baos.toByteArray();
                }
            } else {
                // External command
                ProcessBuilder pb = new ProcessBuilder(tokens);
                pb.environment().putAll(System.getenv());
                pb.redirectErrorStream(false);

                if (currentInput != null) {
                    pb.redirectInput(ProcessBuilder.Redirect.PIPE);
                } else {
                    pb.redirectInput(ProcessBuilder.Redirect.INHERIT);
                }

                if (isLast) {
                    pb.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                    pb.redirectError(ProcessBuilder.Redirect.INHERIT);
                } else {
                    pb.redirectOutput(ProcessBuilder.Redirect.PIPE);
                    pb.redirectError(ProcessBuilder.Redirect.INHERIT);
                }

                Process process = pb.start();

                // Feed stdin if we have buffered input
                if (currentInput != null) {
                    final byte[] inputCopy = currentInput;
                    Thread writer = new Thread(() -> {
                        try (OutputStream os = process.getOutputStream()) {
                            os.write(inputCopy);
                        } catch (IOException e) { /* ignore broken pipe */ }
                    });
                    writer.start();
                }

                if (isLast) {
                    process.waitFor();
                    currentInput = null;
                } else {
                    // Read output into buffer
                    byte[] output = process.getInputStream().readAllBytes();
                    process.waitFor();
                    currentInput = output;
                }
            }
        }
    }

    static void executeBuiltin(List<String> tokens, InputStream stdin, PrintStream stdout) throws Exception {
        String cmd = tokens.get(0);
        switch (cmd) {
            case "echo" -> {
                StringBuilder sb = new StringBuilder();
                for (int i = 1; i < tokens.size(); i++) {
                    if (i > 1) sb.append(' ');
                    sb.append(tokens.get(i));
                }
                stdout.println(sb);
            }
            case "type" -> {
                if (tokens.size() < 2) {
                    stdout.println("type: missing argument");
                    return;
                }
                String target = tokens.get(1);
                if (BUILTINS.contains(target)) {
                    stdout.println(target + " is a shell builtin");
                } else {
                    String found = findInPath(target);
                    if (found != null) {
                        stdout.println(target + " is " + found);
                    } else {
                        stdout.println(target + ": not found");
                    }
                }
            }
            case "pwd" -> stdout.println(System.getProperty("user.dir"));
            case "cd" -> {
                String dir = tokens.size() > 1 ? tokens.get(1) : System.getenv("HOME");
                if (dir == null) dir = "/";
                File f = new File(dir.startsWith("/") ? dir : System.getProperty("user.dir") + "/" + dir);
                if (f.exists() && f.isDirectory()) {
                    System.setProperty("user.dir", f.getCanonicalPath());
                } else {
                    System.err.println("cd: " + dir + ": No such file or directory");
                }
            }
            case "exit" -> {
                int code = tokens.size() > 1 ? Integer.parseInt(tokens.get(1)) : 0;
                System.exit(code);
            }
        }
    }

    static void executeCommand(String line, InputStream stdin, PrintStream stdout) throws Exception {
        List<String> tokens = tokenize(line);
        if (tokens.isEmpty()) return;

        String cmd = tokens.get(0);

        if (BUILTINS.contains(cmd)) {
            executeBuiltin(tokens, stdin == null ? System.in : stdin, stdout);
            return;
        }

        // External command
        ProcessBuilder pb = new ProcessBuilder(tokens);
        pb.environment().putAll(System.getenv());
        pb.redirectErrorStream(false);
        pb.inheritIO();

        Process process = pb.start();
        process.waitFor();
    }

    static String findInPath(String cmd) {
        String pathEnv = System.getenv("PATH");
        if (pathEnv == null) return null;
        for (String dir : pathEnv.split(":")) {
            File f = new File(dir, cmd);
            if (f.exists() && f.canExecute()) return f.getAbsolutePath();
        }
        return null;
    }

    // Tokenizer: handles single/double quotes and backslash escapes
    static List<String> tokenize(String input) {
        List<String> tokens = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inSingle = false, inDouble = false;
        int i = 0;

        while (i < input.length()) {
            char c = input.charAt(i);

            if (inSingle) {
                if (c == '\'') inSingle = false;
                else current.append(c);
            } else if (inDouble) {
                if (c == '"') inDouble = false;
                else if (c == '\\' && i + 1 < input.length()) {
                    char next = input.charAt(i + 1);
                    if (next == '"' || next == '\\' || next == '$' || next == '`' || next == '\n') {
                        current.append(next);
                        i++;
                    } else {
                        current.append(c);
                    }
                } else {
                    current.append(c);
                }
            } else {
                if (c == '\'') { inSingle = true; }
                else if (c == '"') { inDouble = true; }
                else if (c == '\\' && i + 1 < input.length()) {
                    current.append(input.charAt(i + 1));
                    i++;
                } else if (c == ' ' || c == '\t') {
                    if (current.length() > 0) {
                        tokens.add(current.toString());
                        current = new StringBuilder();
                    }
                } else {
                    current.append(c);
                }
            }
            i++;
        }

        if (current.length() > 0) tokens.add(current.toString());
        return tokens;
    }
}