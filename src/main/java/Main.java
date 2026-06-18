import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Scanner;
import java.util.Set;
import java.util.concurrent.TimeUnit;

public class Main {

    private static final String[] BUILTINS = {"echo", "exit", "type", "pwd", "cd", "jobs"};
    private static String currentDir = System.getProperty("user.dir");

    static class Job {
        int number; Process process; String command;
        Job(int number, Process process, String command) {
            this.number = number; this.process = process; this.command = command;
        }
    }

    private static List<Job> jobList = new ArrayList<>();

    private static int getNextJobNumber() {
        Set<Integer> used = new HashSet<>();
        for (Job job : jobList) used.add(job.number);
        int num = 1;
        while (used.contains(num)) num++;
        return num;
    }

    public static void main(String[] args) throws Exception {
        Scanner scanner = new Scanner(System.in);

        while (true) {
            reapBeforePrompt();
            System.out.print("$ ");
            System.out.flush();

            if (!scanner.hasNextLine()) break;
            String input = scanner.nextLine().trim();
            if (input.isEmpty()) continue;

            List<String> tokens = parseInput(input);
            if (tokens.isEmpty()) continue;

            boolean runInBackground = false;
            if (tokens.get(tokens.size() - 1).equals("&")) {
                runInBackground = true;
                tokens.remove(tokens.size() - 1);
                if (tokens.isEmpty()) continue;
            }

            if (tokens.contains("|")) {
                executePipeline(tokens);
                continue;
            }

            String command = tokens.get(0);
            List<String> cmdArgs = new ArrayList<>();
            String stdoutFile = null, stderrFile = null;
            boolean stdoutAppend = false, stderrAppend = false;

            for (int i = 1; i < tokens.size(); i++) {
                String tok = tokens.get(i);
                if ((tok.equals(">") || tok.equals("1>")) && i + 1 < tokens.size()) {
                    stdoutFile = tokens.get(++i); stdoutAppend = false;
                } else if (tok.equals("2>") && i + 1 < tokens.size()) {
                    stderrFile = tokens.get(++i); stderrAppend = false;
                } else if ((tok.equals(">>") || tok.equals("1>>")) && i + 1 < tokens.size()) {
                    stdoutFile = tokens.get(++i); stdoutAppend = true;
                } else if (tok.equals("2>>") && i + 1 < tokens.size()) {
                    stderrFile = tokens.get(++i); stderrAppend = true;
                } else { cmdArgs.add(tok); }
            }

            if (command.equals("exit")) {
                int code = cmdArgs.isEmpty() ? 0 : Integer.parseInt(cmdArgs.get(0));
                System.exit(code);
            }

            if (isBuiltinCommand(command)) {
                PrintStream savedOut = System.out, savedErr = System.err;
                PrintStream newOut = null, newErr = null;
                try {
                    if (stdoutFile != null) {
                        newOut = new PrintStream(new FileOutputStream(stdoutFile, stdoutAppend));
                        System.setOut(newOut);
                    }
                    if (stderrFile != null) {
                        newErr = new PrintStream(new FileOutputStream(stderrFile, stderrAppend));
                        System.setErr(newErr);
                    }
                    // Build full command list: command + args (no redirects)
                    List<String> builtinCmd = new ArrayList<>();
                    builtinCmd.add(command);
                    builtinCmd.addAll(cmdArgs);
                    runBuiltin(builtinCmd);
                } finally {
                    System.setOut(savedOut); System.setErr(savedErr);
                    if (newOut != null) { newOut.flush(); newOut.close(); }
                    if (newErr != null) { newErr.flush(); newErr.close(); }
                }
                continue;
            }

            File executable = findInPath(command);
            if (executable != null) {
                List<String> cmdList = new ArrayList<>();
                cmdList.add(command); cmdList.addAll(cmdArgs);
                ProcessBuilder pb = new ProcessBuilder(cmdList);
                if (stdoutFile != null) {
                    File f = new File(stdoutFile);
                    pb.redirectOutput(stdoutAppend ? ProcessBuilder.Redirect.appendTo(f) : ProcessBuilder.Redirect.to(f));
                } else { pb.redirectOutput(ProcessBuilder.Redirect.INHERIT); }
                if (stderrFile != null) {
                    File f = new File(stderrFile);
                    pb.redirectError(stderrAppend ? ProcessBuilder.Redirect.appendTo(f) : ProcessBuilder.Redirect.to(f));
                } else { pb.redirectError(ProcessBuilder.Redirect.INHERIT); }
                Process process = pb.start();
                process.getOutputStream().close();
                if (runInBackground) {
                    int jobNum = getNextJobNumber();
                    long pid = process.pid();
                    String jobCmd = command + (cmdArgs.isEmpty() ? "" : " " + String.join(" ", cmdArgs));
                    System.out.println("[" + jobNum + "] " + pid);
                    jobList.add(new Job(jobNum, process, jobCmd));
                } else { process.waitFor(); }
                continue;
            }

            System.err.println(command + ": command not found");
        }
    }

    // Runs a builtin command — used in both main loop and pipeline context
    private static void runBuiltin(List<String> cmd) {
        String command = cmd.get(0);
        List<String> args = cmd.size() > 1 ? cmd.subList(1, cmd.size()) : new ArrayList<>();

        switch (command) {
            case "echo":
                System.out.println(String.join(" ", args));
                break;

            case "type":
                if (!args.isEmpty()) handleType(args.get(0));
                break;

            case "pwd":
                System.out.println(currentDir);
                break;

            case "jobs":
                printJobs();
                break;

            case "cd":
                String target = args.isEmpty() ? "~" : args.get(0);

                if (target.equals("~") || target.isEmpty()) {
                    String home = System.getenv("HOME");
                    if (home == null) home = System.getProperty("user.home");
                    currentDir = home;
                } else {
                    if (target.startsWith("~/")) {
                        String home = System.getenv("HOME");
                        if (home == null) home = System.getProperty("user.home");
                        target = home + target.substring(1);
                    }
                    File dir = target.startsWith("/")
                            ? new File(target)
                            : new File(currentDir, target);
                    try {
                        if (dir.exists() && dir.isDirectory()) {
                            currentDir = dir.getCanonicalPath();
                        } else {
                            // ✅ FIX: This was missing — print error for non-existent directory
                            System.err.println("cd: " + args.get(0) + ": No such file or directory");
                        }
                    } catch (Exception e) {
                        System.err.println("cd: " + args.get(0) + ": No such file or directory");
                    }
                }
                break;
        }
    }

    private static void executePipeline(List<String> tokens) throws Exception {
        List<List<String>> commands = new ArrayList<>();
        List<String> cur = new ArrayList<>();
        for (String tok : tokens) {
            if (tok.equals("|")) {
                if (!cur.isEmpty()) { commands.add(new ArrayList<>(cur)); cur.clear(); }
            } else { cur.add(tok); }
        }
        if (!cur.isEmpty()) commands.add(cur);
        if (commands.size() < 2) return;

        int n = commands.size();
        boolean[] builtin = new boolean[n];
        boolean anyBuiltin = false;
        for (int i = 0; i < n; i++) {
            builtin[i] = isBuiltinCommand(commands.get(i).get(0));
            if (builtin[i]) anyBuiltin = true;
        }

        if (!anyBuiltin) {
            runExternalPipeline(commands);
            return;
        }

        if (n == 2) {
            if (builtin[0] && !builtin[1]) {
                // BUILTIN | external: capture builtin output, feed to external stdin
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                PrintStream savedOut = System.out;
                System.setOut(new PrintStream(baos));
                runBuiltin(commands.get(0));
                System.out.flush();
                System.setOut(savedOut);

                ProcessBuilder pb = new ProcessBuilder(commands.get(1));
                pb.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                pb.redirectError(ProcessBuilder.Redirect.INHERIT);
                Process p = pb.start();
                p.getOutputStream().write(baos.toByteArray());
                p.getOutputStream().close();
                p.waitFor();

            } else if (!builtin[0] && builtin[1]) {
                // external | BUILTIN: drain external output, run builtin normally
                ProcessBuilder pb = new ProcessBuilder(commands.get(0));
                pb.redirectInput(ProcessBuilder.Redirect.INHERIT);
                pb.redirectError(ProcessBuilder.Redirect.INHERIT);
                Process p = pb.start();

                Thread drainer = new Thread(() -> {
                    try {
                        byte[] buf = new byte[8192];
                        while (p.getInputStream().read(buf) != -1) {}
                    } catch (Exception ignored) {}
                });
                drainer.setDaemon(true);
                drainer.start();

                runBuiltin(commands.get(1));
                p.waitFor();

            } else {
                // Both builtins
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                PrintStream savedOut = System.out;
                System.setOut(new PrintStream(baos));
                runBuiltin(commands.get(0));
                System.out.flush();
                System.setOut(savedOut);
                runBuiltin(commands.get(1));
            }
        } else {
            // Multi-command — use external pipeline (handles all-external)
            runExternalPipeline(commands);
        }
    }

    private static void runExternalPipeline(List<List<String>> commands) throws Exception {
        int n = commands.size();
        List<ProcessBuilder> builders = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            ProcessBuilder pb = new ProcessBuilder(commands.get(i));
            pb.redirectError(ProcessBuilder.Redirect.INHERIT);
            if (i == 0) pb.redirectInput(ProcessBuilder.Redirect.INHERIT);
            if (i == n - 1) pb.redirectOutput(ProcessBuilder.Redirect.INHERIT);
            builders.add(pb);
        }
        List<Process> processes = ProcessBuilder.startPipeline(builders);
        for (Process p : processes) p.waitFor();
    }

    private static boolean isBuiltinCommand(String cmd) {
        for (String b : BUILTINS) { if (b.equals(cmd)) return true; }
        return false;
    }

    private static void reapBeforePrompt() {
        int size = jobList.size();
        List<Job> toRemove = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            Job job = jobList.get(i);
            if (job.process.isAlive()) {
                try { job.process.waitFor(50, TimeUnit.MILLISECONDS); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            }
            if (!job.process.isAlive()) {
                String marker = (i == size - 1) ? "+" : (i == size - 2) ? "-" : " ";
                System.out.println("[" + job.number + "]" + marker + "  Done" + " ".repeat(17) + job.command);
                toRemove.add(job);
            }
        }
        jobList.removeAll(toRemove);
    }

    private static void printJobs() {
        int size = jobList.size();
        List<Job> toRemove = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            Job job = jobList.get(i);
            if (job.process.isAlive()) {
                try { job.process.waitFor(50, TimeUnit.MILLISECONDS); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            }
            String marker = (i == size - 1) ? "+" : (i == size - 2) ? "-" : " ";
            boolean alive = job.process.isAlive();
            String line = "[" + job.number + "]" + marker + "  "
                    + (alive ? "Running" : "Done") + " ".repeat(17) + job.command;
            if (alive) line += " &";
            System.out.println(line);
            if (!alive) toRemove.add(job);
        }
        jobList.removeAll(toRemove);
    }

    private static List<String> parseInput(String input) {
        List<String> tokens = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        int i = 0;
        while (i < input.length()) {
            char c = input.charAt(i);
            if (c == '\\') {
                i++;
                if (i < input.length()) { current.append(input.charAt(i)); i++; }
            } else if (c == '\'') {
                i++;
                while (i < input.length() && input.charAt(i) != '\'') current.append(input.charAt(i++));
                if (i < input.length()) i++;
            } else if (c == '"') {
                i++;
                while (i < input.length() && input.charAt(i) != '"') {
                    if (input.charAt(i) == '\\' && i + 1 < input.length()) {
                        char next = input.charAt(i + 1);
                        if (next == '"' || next == '\\' || next == '$' || next == '`') {
                            current.append(next); i += 2;
                        } else { current.append('\\'); i++; }
                    } else { current.append(input.charAt(i++)); }
                }
                if (i < input.length()) i++;
            } else if (c == '|') {
                if (current.length() > 0) { tokens.add(current.toString()); current = new StringBuilder(); }
                tokens.add("|"); i++;
            } else if (c == ' ' || c == '\t') {
                if (current.length() > 0) { tokens.add(current.toString()); current = new StringBuilder(); }
                i++;
            } else { current.append(c); i++; }
        }
        if (current.length() > 0) tokens.add(current.toString());
        return tokens;
    }

    private static void handleType(String cmd) {
        for (String b : BUILTINS) {
            if (b.equals(cmd)) { System.out.println(cmd + " is a shell builtin"); return; }
        }
        File file = findInPath(cmd);
        if (file != null) { System.out.println(cmd + " is " + file.getAbsolutePath()); return; }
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

//Final Commit -- All 34 Stages Completed. 