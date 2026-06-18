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
        int number;
        Process process;
        String command;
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

            // Detect background &
            boolean runInBackground = false;
            if (tokens.get(tokens.size() - 1).equals("&")) {
                runInBackground = true;
                tokens.remove(tokens.size() - 1);
                if (tokens.isEmpty()) continue;
            }

            // ✅ NEW: Detect pipeline — if any token is |, route to pipeline handler
            if (tokens.contains("|")) {
                executePipeline(tokens);
                continue;
            }

            String command = tokens.get(0);
            List<String> cmdArgs = new ArrayList<>();
            String stdoutFile = null;
            String stderrFile = null;
            boolean stdoutAppend = false;
            boolean stderrAppend = false;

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
                } else {
                    cmdArgs.add(tok);
                }
            }

            if (command.equals("exit")) {
                int code = cmdArgs.isEmpty() ? 0 : Integer.parseInt(cmdArgs.get(0));
                System.exit(code);
            }

            boolean isBuiltin = command.equals("echo") || command.equals("type")
                    || command.equals("pwd") || command.equals("cd")
                    || command.equals("jobs");

            if (isBuiltin) {
                PrintStream savedOut = System.out;
                PrintStream savedErr = System.err;
                PrintStream newOut = null;
                PrintStream newErr = null;
                try {
                    if (stdoutFile != null) {
                        newOut = new PrintStream(new FileOutputStream(stdoutFile, stdoutAppend));
                        System.setOut(newOut);
                    }
                    if (stderrFile != null) {
                        newErr = new PrintStream(new FileOutputStream(stderrFile, stderrAppend));
                        System.setErr(newErr);
                    }
                    if (command.equals("echo")) {
                        System.out.println(String.join(" ", cmdArgs));
                    } else if (command.equals("type")) {
                        if (!cmdArgs.isEmpty()) handleType(cmdArgs.get(0));
                    } else if (command.equals("pwd")) {
                        System.out.println(currentDir);
                    } else if (command.equals("cd")) {
                        String target = cmdArgs.isEmpty() ? "~" : cmdArgs.get(0);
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
                                    ? new File(target) : new File(currentDir, target);
                            if (dir.exists() && dir.isDirectory()) {
                                currentDir = dir.getCanonicalPath();
                            } else {
                                System.err.println("cd: " + cmdArgs.get(0) + ": No such file or directory");
                            }
                        }
                    } else if (command.equals("jobs")) {
                        printJobs();
                    }
                } finally {
                    System.setOut(savedOut);
                    System.setErr(savedErr);
                    if (newOut != null) { newOut.flush(); newOut.close(); }
                    if (newErr != null) { newErr.flush(); newErr.close(); }
                }
                continue;
            }

            File executable = findInPath(command);
            if (executable != null) {
                List<String> cmdList = new ArrayList<>();
                cmdList.add(command);
                cmdList.addAll(cmdArgs);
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
                } else {
                    process.waitFor();
                }
                continue;
            }

            System.err.println(command + ": command not found");
        }
    }

    // ✅ NEW: Execute a pipeline of commands connected by |
    private static void executePipeline(List<String> tokens) throws Exception {
        // Split tokens on | to get list of commands
        List<List<String>> commands = new ArrayList<>();
        List<String> currentCmd = new ArrayList<>();

        for (String tok : tokens) {
            if (tok.equals("|")) {
                if (!currentCmd.isEmpty()) {
                    commands.add(new ArrayList<>(currentCmd));
                    currentCmd.clear();
                }
            } else {
                currentCmd.add(tok);
            }
        }
        if (!currentCmd.isEmpty()) commands.add(currentCmd);
        if (commands.size() < 2) return;

        // Build a ProcessBuilder for each command in the pipeline
        List<ProcessBuilder> builders = new ArrayList<>();
        for (int i = 0; i < commands.size(); i++) {
            List<String> cmd = commands.get(i);
            ProcessBuilder pb = new ProcessBuilder(cmd);

            // All processes: stderr → terminal
            pb.redirectError(ProcessBuilder.Redirect.INHERIT);

            // First process: stdin from terminal
            if (i == 0) pb.redirectInput(ProcessBuilder.Redirect.INHERIT);

            // Last process: stdout → terminal
            if (i == commands.size() - 1) pb.redirectOutput(ProcessBuilder.Redirect.INHERIT);

            builders.add(pb);
        }

        // ✅ startPipeline connects stdout→stdin between each adjacent pair
        List<Process> processes = ProcessBuilder.startPipeline(builders);

        // Wait for all processes to complete
        for (Process p : processes) {
            p.waitFor();
        }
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
                // ✅ NEW: | is a special token separator (like space)
                if (current.length() > 0) { tokens.add(current.toString()); current = new StringBuilder(); }
                tokens.add("|");
                i++;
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