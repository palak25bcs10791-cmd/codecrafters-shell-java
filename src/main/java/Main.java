import java.util.*;
import java.io.*;

public class Shell {
    // The "file" (jobTable) starts as null/empty
    private static final List<Job> jobTable = new ArrayList<>();
    private static int jobCounter = 1;

    static class Job {
        int id;
        Process process;
        String command;

        Job(int id, Process process, String command) {
            this.id = id;
            this.process = process;
            this.command = command;
        }
    }

    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);
        while (true) {
            System.out.print("$ ");
            if (!scanner.hasNextLine()) break;
            String input = scanner.nextLine().trim();
            if (input.isEmpty()) continue;

            if (input.equals("jobs")) {
                handleJobs();
            } else if (input.endsWith("&")) {
                String cmd = input.substring(0, input.length() - 1).trim();
                startBackgroundJob(cmd);
            }
            // Add your other shell command logic here...
        }
    }

    private static void startBackgroundJob(String command) {
        try {
            // Split by whitespace to create command array
            ProcessBuilder pb = new ProcessBuilder(command.split("\\s+"));
            Process p = pb.start();
            jobTable.add(new Job(jobCounter++, p, command));
            // Output PID as required by the tester
            System.out.println("[" + (jobCounter - 1) + "] " + p.pid());
        } catch (IOException e) {
            // Handle execution errors (e.g., command not found)
        }
    }

    private static void handleJobs() {
        Iterator<Job> iterator = jobTable.iterator();
        while (iterator.hasNext()) {
            Job job = iterator.next();
            
            // Check if process is still running without blocking
            if (!job.process.isAlive()) {
                // Task: Display as Done and remove from table
                System.out.printf("[%d]+  Done                    %s%n", job.id, job.command);
                iterator.remove(); 
            } else {
                // Task: Display as Running with trailing &
                System.out.printf("[%d]+  Running                 %s &%n", job.id, job.command);
            }
        }
    }
}