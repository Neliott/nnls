package ch.heigvd.commands;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.List;

import ch.heigvd.Main;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;
import picocli.CommandLine;

/**
 * Shared utility methods, test constants, and base test harness for CLI and steganography test suites.
 * <br/> Copied from: {@link <a href="https://github.com/Neliott/dai-pw1/blob/main/src/test/java/ch/heigvd/TestUtils.java">dai-pw1</a>}
 */
public final class TestUtils {
    private TestUtils() {
        // Utility class, do not instantiate
    }

    /**
     * Base harness for CLI tests encapsulating stream redirection, temp directory,
     * picocli command initialization, and lifecycle setup/teardown.
     */
    public abstract static class CliTest {

        protected final PrintStream originalOut = System.out;
        protected final PrintStream originalErr = System.err;
        protected ByteArrayOutputStream out;
        protected ByteArrayOutputStream err;
        protected CommandLine cmd;

        @BeforeEach
        void setUpCli() {
            out = new ByteArrayOutputStream();
            err = new ByteArrayOutputStream();
            System.setOut(new PrintStream(out));
            System.setErr(new PrintStream(err));
            cmd = TestUtils.createConfiguredCommand(new Main(), out, err);
        }

        @AfterEach
        void tearDownCli() {
            System.setOut(originalOut);
            System.setErr(originalErr);
        }

        protected void assertError(int expectedExitCode, String expectedErrorMessage, String... args) {
            TestUtils.assertError(cmd, err, expectedExitCode, expectedErrorMessage, args);
        }
    }

    /**
     * Creates a picocli {@link CommandLine} instance configured with redirected
     * standard and error streams to capture output in memory.
     *
     * @param command the command object (e.g., Main, HideCommand, ExtractCommand)
     * @param out standard output capture stream
     * @param err standard error capture stream
     * @return a configured {@link CommandLine} instance
     */
    public static CommandLine createConfiguredCommand(Object command, ByteArrayOutputStream out, ByteArrayOutputStream err) {
        CommandLine cmd = new CommandLine(command);
        cmd.setOut(new PrintWriter(out, true));
        cmd.setErr(new PrintWriter(err, true));
        return cmd;
    }

    /**
     * Executes the command line with the provided arguments and asserts that it fails
     * with the expected exit code and error message in standard error.
     *
     * @param cmd the configured {@link CommandLine} to execute
     * @param err standard error capture stream to inspect
     * @param expectedExitCode the expected CLI exit status code
     * @param expectedErrorMessage the snippet expected to be present in error output
     * @param args the command line arguments
     */
    public static void assertError(CommandLine cmd, ByteArrayOutputStream err, int expectedExitCode, String expectedErrorMessage, String... args) {
        int exitCode = cmd.execute(args);
        assertEquals(expectedExitCode, exitCode);
        assertTrue(err.toString().contains(expectedErrorMessage), "Expected error containing: " + expectedErrorMessage);
    }
}
