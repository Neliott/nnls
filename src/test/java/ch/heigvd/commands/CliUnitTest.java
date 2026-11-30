package ch.heigvd.commands;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for the CLI layer using standard java.io APIs
 * <br/> Copied from: {@link <a href="https://github.com/Neliott/dai-pw1/blob/main/src/test/java/ch/heigvd/CliUnitTest.java">dai-pw1</a>}
 */
public class CliUnitTest extends TestUtils.CliTest{

    // --- Main Command Tests ---

    @Test
    void givenHelpOption_whenExecutingMain_thenSuccessAndDisplaysUsage() {
        // Given: --help option, When: executed, Then: exit 0 and usage
        assertEquals(0, cmd.execute("--help"));
        assertTrue(out.toString().contains("Usage:") && out.toString().contains("client") && out.toString().contains("server"));
    }

    @Test
    void givenVersionOption_whenExecutingMain_thenSuccessAndDisplaysVersion() {
        // Given: --version option, When: executed, Then: exit 0 and version
        assertEquals(0, cmd.execute("--version"));
        assertTrue(out.toString().contains("1.0.0"));
    }

    @Test
    void givenNoArguments_whenExecutingMain_thenFailsWithExitCodeTwo() {
        // Given: no arguments, When/Then: exit 2 and missing subcommand
        assertError(2, "Missing required subcommand");
    }

    @Test
    void givenUnknownSubcommand_whenExecutingMain_thenFails() {
        // Given: unknown subcommand, When/Then: non-zero exit code
        assertNotEquals(0, cmd.execute("unknown-cmd"));
        assertTrue(err.toString().contains("unknown-cmd") || err.toString().contains("Unmatched argument"));
    }

    @Test
    void givenUnknownOption_whenExecutingMain_thenFails() {
        // Given: unknown option, When/Then: exit 2 and unknown option
        assertError(2, "Unknown option: '--invalid'", "--invalid");
    }

    // --- Client Command Tests ---

    @Test
    void givenClientHelp_whenExecuted_thenDisplaysOptions() {
        // Given: client --help, When/Then: exit 0 and options
        assertEquals(0, cmd.execute("client", "--help"));
        String stdout = out.toString();
        assertTrue(stdout.contains("--host") && stdout.contains("--port"));
    }

    @Test
    void givenClientWithoutOptions_whenExecuted_thenFailsWithExitCodeTwo() {
        // Given: client without options, When/Then: exit 2 and missing options
        assertError(2, "Missing required option", "client");
    }

    @Test
    void givenClientWithOptions_whenExecuted_thenSucceedWithFailedToConnect() {
        // Given: client without options, When/Then: exit 0
        int exitCode = cmd.execute("client", "--host=localhost");
        assertEquals(0, exitCode);
        assertTrue(out.toString().contains("Connection error: Connection refused: "));
    }

    // --- Server Command Tests ---

    @Test
    void givenServerHelp_whenExecuted_thenDisplaysOptions() {
        // Given: server --help, When/Then: exit 0 and options
        assertEquals(0, cmd.execute("server", "--help"));
        String stdout = out.toString();
        assertTrue(stdout.contains("--port"));
    }
}
