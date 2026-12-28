package io.quarkmind.sc2.emulated;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;

import java.lang.reflect.Method;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Nothing is settled without a test (docs/sc2-physics-constants.md §0). Reads the table "Settled rules and the tests that
 * hold them" and the ladder in docs/sc2-worker-ladder.md.
 */
class SettledRulesTest {

    private static final Path    DOC      = Path.of("../docs/sc2-physics-constants.md");
    private static final Path    LADDER   = Path.of("../docs/sc2-worker-ladder.md");
    private static final Path    PROFILER = Path.of("src/test/resources/profiler");
    private static final Path    SOURCES  = Path.of("src/test/java/io/quarkmind/sc2");
    /** A closeness or limit in an assertion: AssertJ's, JUnit's delta, or a comparison inside assertTrue. */
    private static final Pattern LIMIT    = Pattern.compile("\\.(isCloseTo|isNotCloseTo|isBetween|isStrictlyBetween|isLessThan|isGreaterThan)\\w*\\("
                                                            + "|assertEquals\\([^;]*,\\s*[0-9]*\\.[0-9]+[fd]?\\s*\\);"
                                                            + "|assertTrue\\([^;\"]*(?<!-)[<>]");
    private static final Pattern QUOTED   = Pattern.compile("`([^`]+)`");
    /** A recording with a live enemy is no evidence (CLAUDE.md, first gotcha); a missing field counts as a live enemy. */
    private static final Pattern WITHOUT_ENEMY = Pattern.compile("\"opponentRemoved\"\\s*:\\s*true");

    /** Each rule names a test of the default suite, and recordings that exist and in which no enemy lived. */
    @Test
    void everySettledRuleHasATestAndARecording() throws Exception {
        List<String> wrong = new ArrayList<>();
        List<String[]> rules = rows("| Rung | Rule | State | Test | Recordings |");
        assertTrue(rules.size() > 10, "the table was not found");
        for (String[] rule : rules) {
            String       name  = rule[0] + " " + rule[1];
            List<String> tests = quoted(rule[3]);
            if (tests.isEmpty()) {wrong.add(name + ": no test");}
            for (String test : tests) {
                String fault = fault(test);
                if (fault != null) {wrong.add(name + ": " + test + " " + fault);}
            }
            if (!rule[2].startsWith("Held") && !rule[2].startsWith("Open") && !rule[2].startsWith("SC2 only")) {wrong.add(name + ": state must be Held, Open or SC2 only");}
            if (rule[4].isBlank()) {wrong.add(name + ": no recording");}
            if (!rule[4].startsWith("every")) {
                for (String recording : quoted(rule[4])) {
                    List<Path> files = recorded(recording);
                    if (files.isEmpty()) {wrong.add(name + ": no recording " + recording);}
                    for (Path file : files) {
                        if (!WITHOUT_ENEMY.matcher(Files.readString(file)).find()) {wrong.add(name + ": a live enemy in " + file.getFileName());}
                    }
                }
            }
        }
        assertEquals(List.of(), wrong);
    }

    @Test
    void everyClosedRungHasARule() throws Exception {
        Set<String> rungs = new TreeSet<>(), closed = new TreeSet<>();
        for (String[] rule : rows("| Rung | Rule | State | Test | Recordings |")) {rungs.add(rule[0]);}
        for (String[] rung : rows(LADDER, "| Rung | What |")) {if (rung[2].startsWith("**Closed")) {closed.add(rung[0]);}}
        assertTrue(closed.size() > 4, "the ladder was not found");
        closed.removeAll(rungs);
        assertEquals(Set.of(), closed);
    }

    @Test
    void everyOpenRungHasAnIssueAndUseCases() throws Exception {
        String       text  = Files.readString(LADDER);
        List<String> wrong = new ArrayList<>();
        int          open  = 0;
        for (String[] rung : rows(LADDER, "| Rung | What |")) {
            if (rung[2].startsWith("**Closed")) {continue;}
            open++;
            if (!rung[3].matches("#\\d+")) {wrong.add(rung[0] + ": no issue");}
            if (!text.contains("**" + rung[0] + " — " + rung[3] + ": ")) {wrong.add(rung[0] + ": no use cases");}
        }
        assertTrue(open > 0, "the ladder was not found");
        assertEquals(List.of(), wrong);
    }

    /** The tests that hold the settled rules compare for equality only. */
    @Test
    void settledRulesAllowNoTolerance() throws Exception {
        List<String> loose = new ArrayList<>();
        Set<String>  names = new TreeSet<>();
        for (String[] rule : rows("| Rung | Rule | State | Test | Recordings |")) {
            for (String test : quoted(rule[3])) {names.add(test.split("#")[0]);}
        }
        assertTrue(names.size() > 5, "the table was not found");
        for (String name : names) {
            int limits = limits(SOURCES.resolve("emulated/" + name + ".java"));
            if (limits > 0) {loose.add(name + ": " + limits);}
        }
        assertEquals(List.of(), loose);
    }

    /**
     * Limits left in the other emulator and playbook tests, pinned in {@code limits-left.txt}. Some are harmless ("at least
     * one delivery"), others hide how far the emulator is from SC2. Never add one: compare with SC2 for equality, or pin
     * the exact difference. Lower the number when one goes.
     */
    @Test
    void noNewLimits() throws Exception {
        List<String> actual = new ArrayList<>();
        for (String folder : List.of("emulated", "playbook")) {
            try (Stream<Path> files = Files.list(SOURCES.resolve(folder))) {
                for (Path file : files.filter(f -> f.toString().endsWith(".java") && !f.endsWith("SettledRulesTest.java")).sorted().toList()) {
                    int limits = limits(file);
                    if (limits > 0) {actual.add(folder + "/" + file.getFileName() + " " + limits);}
                }
            }
        }
        assertEquals(Files.readString(PROFILER.resolve("../limits-left.txt")).strip(), String.join("\n", actual));
    }

    private static int limits(Path source) throws Exception {
        int count = 0;
        for (Matcher m = LIMIT.matcher(Files.readString(source)); m.find(); ) {count++;}
        return count;
    }

    /** What is wrong with "Class#method" as a test of the default suite, or null. */
    private static String fault(String test) {
        String[] part = test.split("#");
        if (part.length != 2) {return "must be Class#method";}
        Class<?> type;
        try {
            type = Class.forName(SettledRulesTest.class.getPackageName() + "." + part[0]);
        } catch (ClassNotFoundException e) {
            return "does not exist";
        }
        Method method = Arrays.stream(type.getDeclaredMethods()).filter(m -> m.getName().equals(part[1])).findFirst().orElse(null);
        if (method == null) {return "does not exist";}
        if (!method.isAnnotationPresent(Test.class) && !method.isAnnotationPresent(ParameterizedTest.class)) {return "is not a test";}
        if (method.isAnnotationPresent(Disabled.class) || type.isAnnotationPresent(Disabled.class)) {return "is disabled";}
        if (method.getAnnotationsByType(Tag.class).length + type.getAnnotationsByType(Tag.class).length > 0) {return "is tagged, so the default suite may skip it";}
        return null;
    }

    /** The recordings a pattern of the table names, "noenemy/start-12w-*" or "p2p-rest-*". */
    private static List<Path> recorded(String pattern) throws Exception {
        String folder  = pattern.contains("/") ? pattern.substring(0, pattern.lastIndexOf('/')) : "";
        var    matcher = FileSystems.getDefault().getPathMatcher("glob:" + pattern.substring(pattern.lastIndexOf('/') + 1) + "{,-run1}.json");
        try (Stream<Path> files = Files.list(PROFILER.resolve(folder))) {return files.filter(f -> matcher.matches(f.getFileName())).toList();}
    }

    private static List<String[]> rows(String header) throws Exception {return rows(DOC, header);}

    private static List<String[]> rows(Path file, String header) throws Exception {
        List<String> lines = Files.readAllLines(file);
        int          at    = 0;
        while (at < lines.size() && !lines.get(at).startsWith(header)) {at++;}
        List<String[]> rows = new ArrayList<>();
        for (int i = at + 2; i < lines.size() && lines.get(i).startsWith("|"); i++) {
            rows.add(Arrays.stream(lines.get(i).substring(1).split("\\|")).map(String::trim).toArray(String[]::new));
        }
        return rows;
    }

    private static List<String> quoted(String cell) {
        List<String> out = new ArrayList<>();
        for (Matcher m = QUOTED.matcher(cell); m.find(); ) {out.add(m.group(1));}
        return out;
    }
}
