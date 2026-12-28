package io.quarkmind.sc2.emulated;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Runs a Python script of {@code src/test/resources/profiler/} and keeps what it says. After 10 minutes it is stopped and has failed. */
record ProfilerScript(int exitCode, String output) {

    static ProfilerScript run(String script, String... arguments) throws IOException, InterruptedException {
        var command = new ArrayList<>(List.of("python3", "-B", Path.of("src/test/resources/profiler", script).toString()));
        command.addAll(List.of(arguments));
        File said = File.createTempFile("profiler-script", ".txt");
        try {
            Process process = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(said).start();
            boolean finished = process.waitFor(10, TimeUnit.MINUTES);
            if (!finished) {
                process.descendants().forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
            }
            String output = Files.readString(said.toPath());
            return finished ? new ProfilerScript(process.exitValue(), output) : new ProfilerScript(-1, "not finished after 10 minutes:\n" + output);
        } finally {
            Files.delete(said.toPath());
        }
    }
}
