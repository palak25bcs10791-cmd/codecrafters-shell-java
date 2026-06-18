import java.io.*;
import java.util.*;
import java.util.concurrent.*;

public class Main {

    static final Set<String> BUILTINS = Set.of("echo", "exit", "type", "pwd", "cd");

    static final Map<Integer, JobEntry> jobs = new LinkedHashMap<>();
    static int nextJobId = 1;

    static class JobEntry {
        int id;
        Process process;
        String command;
        volatile boolean done = false;

        JobEntry(int id, Process process, String command) {
            this.id = id;
            this.process = process;
            this.command = command;
        }
    }

    public static void main(String[] args) throws Exception {
        BufferedReader reader = new BufferedReader(new InputStreamReader(System.in));

        while (true) {
            // Before printing prompt, notify any completed background jobs
            checkCompletedJobs();

            System.out.print("$ ");
            System.out.flush();

            String line = reader.readLine();
            if (line == null) break;
            line = line.trim();
            if (line.isEmpty()) continue;

            boolean background = false;
            if (line.endsWith("&")) {
                background = true;
                line = line.substring(0, line.length() - 1).trim();
            }

            if (background) {
                runBackground(line);
            } else if (line.contains("|")) {
                executePipeline(line);
            } else {
                executeCommand(line, null, System.out);
            }
        }
    }

    static void checkCompletedJobs() {
        List<Integer> toRemove = new ArrayList<>();
        for (Map.Entry<Integer, JobEntry> entry : jobs.entrySet()) {
            JobEntry job = entry.getValue();
            if (job.done) {
                System.out.println("[" + job.id + "]+  Done                 " + job.command);
                System.out.flush();
                toRemove.add(entry.getKey());
            }
        }
        for (int id : toRemove) {
            jobs.remove(id);
        }
    }

    static void runBackground(String line) throws Exception {
        List<String> tokens = tokenize(line);
        if (tokens.isEmpty()) return;

        // Find next available job id
        int jobId;
        if (jobs.isEmpty()) {
            nextJobId = 1;
        }
        jobId = nextJobId++;

        ProcessBuilder pb = new ProcessBuilder(tokens);
        pb.environment().putAll(System.getenv());
        pb.inheritIO();
        Process process = pb.start();

        JobEntry job = new JobEntry(jobId, process, line);
        jobs.put(jobId, job);

        System.out.println("[" + jobId + "] " + process.pid());
        System.out.flush();

        // Watch for completion
        Thread watcher = new Thread(() -> {
            try {
                process.waitFor();
                job.done = true;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        watcher.setDaemon(true);
        watcher.start();
    }

    static List<String> splitPipe(String line) {
        List<String> segments = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inSingle = false, inDouble = false;

        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '\'' && !inDouble)     { inSingle = !inSingle; current.append(c); }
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

        List<List<String>> tokensList = new ArrayList<>();
        List<Boolean> isBuiltinList = new ArrayList<>();
        for (String seg : segments) {
            List<String> tokens = tokenize(seg);
            tokensList.add(tokens);
            isBuiltinList.add(!tokens.isEmpty() && BUILTINS.contains(tokens.get(0)));
        }

        boolean allExternal = isBuiltinList.stream().noneMatch(b -> b);
        if (allExternal) {
            runExternalRun(tokensList, null, true);
            return;
        }

        byte[] currentInput = null;
        int i = 0;
        while (i < n) {
            if (!isBuiltinList.get(i)) {
                int j = i;
                while (j < n && !isBuiltinList.get(j)) j++;
                currentInput = runExternalRun(tokensList.subList(i, j), currentInput, j == n);
                i = j;
            } else {
                List<String> tokens = tokensList.get(i);
                boolean isLast = (i == n - 1);
                InputStream inStream = currentInput == null ? System.in
                                                            : new ByteArrayInputStream(currentInput);
                if (isLast) {
                    executeBuiltin(tokens, inStream, System.out);
                    currentInput = null;
                } else {
                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    executeBuiltin(tokens, inStream, new PrintStream(baos));
                    currentInput = baos.toByteArray();
                }
                i++;
            }
        }
    }

    static byte[] runExternalRun(List<List<String>> tokensList, byte[] stdinBytes, boolean lastInPipeline)
            throws Exception {
        int m = tokensList.size();
        List<ProcessBuilder> builders = new ArrayList<>();

        for (int k = 0; k < m; k++) {
            ProcessBuilder pb = new ProcessBuilder(tokensList.get(k));
            pb.environment().putAll(System.getenv());
            pb.redirectError(ProcessBuilder.Redirect.INHERIT);

            if (k == 0 && stdinBytes == null) {
                pb.redirectInput(ProcessBuilder.Redirect.INHERIT);
            } else if (k == 0) {
                pb.redirectInput(ProcessBuilder.Redirect.PIPE);
            }

            if (k == m - 1 && lastInPipeline) {
                pb.redirectOutput(ProcessBuilder.Redirect.INHERIT);
            }

            builders.add(pb);
        }

        List<Process> procs = ProcessBuilder.startPipeline(builders);

        List<Thread> threads = new ArrayList<>();

        if (stdinBytes != null) {
            final byte[] data = stdinBytes;
            final OutputStream os = procs.get(0).getOutputStream();
            Thread t = new Thread(() -> {
                try (OutputStream out = os) { out.write(data); }
                catch (IOException e) { /* broken pipe ok */ }
            });
            t.start();
            threads.add(t);
        }

        byte[] result = null;
        if (!lastInPipeline) {
            result = procs.get(m - 1).getInputStream().readAllBytes();
        }

        for (Process p : procs) p.waitFor();
        for (Thread t : threads) t.join();

        return result;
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
                if (tokens.size() < 2) { stdout.println("type: missing argument"); return; }
                String target = tokens.get(1);
                if (BUILTINS.contains(target)) {
                    stdout.println(target + " is a shell builtin");
                } else {
                    String found = findInPath(target);
                    if (found != null) stdout.println(target + " is " + found);
                    else               stdout.println(target + ": not found");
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
        ProcessBuilder pb = new ProcessBuilder(tokens);
        pb.environment().putAll(System.getenv());
        pb.inheritIO();
        pb.start().waitFor();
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
                        current.append(next); i++;
                    } else {
                        current.append(c);
                    }
                } else {
                    current.append(c);
                }
            } else {
                if      (c == '\'') { inSingle = true; }
                else if (c == '"')  { inDouble = true; }
                else if (c == '\\' && i + 1 < input.length()) { current.append(input.charAt(++i)); }
                else if (c == ' ' || c == '\t') {
                    if (current.length() > 0) { tokens.add(current.toString()); current = new StringBuilder(); }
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