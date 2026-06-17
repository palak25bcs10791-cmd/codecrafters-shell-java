import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Scanner;

public class Main {
    private static final String[] BUILTINS = {"echo", "exit", "type", "pwd", "cd", "jobs"};
    private static String currentDir = System.getProperty("user.dir");
    private static List<Job> jobList = new ArrayList<>();
    private static int nextJobNumber = 1;

    static class Job {
        int number;
        Process process;
        String command;

        Job(int number, Process process, String command) {
            this.number = number;
            this.process = process;
            this.command = command;
        }
    }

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

            boolean runInBackground = false;
            if (tokens.get(tokens.size() - 1).equals("&")) {
                runInBackground = true;
                tokens.remove(tokens.size() - 1);
                if (tokens.isEmpty()) continue;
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
                    stdoutFile = tokens.get(++i);
                } else if (tok.equals("2>") && i + 1 < tokens.size()) {
                    stderrFile = tokens.get(++i);
                } else if ((tok.equals(">>") || tok.equals("1>>")) && i + 1 < tokens.size()) {
                    stdoutFile = tokens.get(++i); stdoutAppend = true;
                } else if (tok.equals("2>>") && i + 1 < tokens.size()) {
                    stderrFile = tokens.get(++i); stderrAppend = true;
                } else {
                    cmdArgs.add(tok);
                }
            }

            if (command.equals("exit")) {
                System.exit(cmdArgs.isEmpty() ? 0 : Integer.parseInt(cmdArgs.get(0)));
            }

            if (command.equals("jobs")) {
                printJobs();
                continue;
            }

            // Builtin handling (simplified for focus)
            if (isBuiltin(command)) {
                handleBuiltin(command, cmdArgs, stdoutFile, stderrFile, stdoutAppend, stderrAppend);
                continue;
            }

            // External program
            File executable = findInPath(command);
            if (executable != null) {
                List<String> cmdList = new ArrayList<>();
                cmdList.add(executable.getAbsolutePath());
                cmdList.addAll(cmdArgs);

                ProcessBuilder pb = new ProcessBuilder(cmdList);
                if (stdoutFile != null) pb.redirectOutput(stdoutAppend ? ProcessBuilder.Redirect.appendTo(new File(stdoutFile)) : ProcessBuilder.Redirect.to(new File(stdoutFile)));
                if (stderrFile != null) pb.redirectError(stderrAppend ? ProcessBuilder.Redirect.appendTo(new File(stderrFile)) : ProcessBuilder.Redirect.to(new File(stderrFile)));

                Process process = pb.start();
                if (runInBackground) {
                    int jobNum = nextJobNumber++;
                    jobList.add(new Job(jobNum, process, command + " " + String.join(" ", cmdArgs)));
                    // Only print PID if explicitly required by your specific test suite instructions
                } else {
                    process.waitFor();
                }
            } else {
                System.err.println(command + ": command not found");
            }
        }
    }

    private static void printJobs() {
        Iterator<Job> iterator = jobList.iterator();
        List<Job> toRemove = new ArrayList<>();

        while (iterator.hasNext()) {
            Job job = iterator.next();
            if (!job.process.isAlive()) {
                System.out.printf("[%d]+  Done                    %s%n", job.number, job.command);
                toRemove.add(job);
            } else {
                System.out.printf("[%d]+  Running                 %s &%n", job.number, job.command);
            }
        }
        jobList.removeAll(toRemove);
    }

    // ... Keep your existing parseInput, findInPath, and handleBuiltin methods here ...
    private static boolean isBuiltin(String cmd) {
        for (String b : BUILTINS) if (b.equals(cmd)) return true;
        return false;
    }
    
    // Include parseInput, findInPath, and handleBuiltin from your previous code here.
}