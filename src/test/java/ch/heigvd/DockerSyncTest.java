package ch.heigvd;

import ch.heigvd.server.TcpServer;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-End integration test suite covering:
 * 1. Direct multi-client collaborative workflows over real TCP sockets.
 * 2. Simultaneous concurrent push race conditions.
 * 3. Full live containerized synchronization via Docker Compose.
 */
public class DockerSyncTest {

    private static final Path WS_CLIENT1 = Paths.get("workspace", "client1");
    private static final Path WS_CLIENT2 = Paths.get("workspace", "client2");
    private static final Path NOTES1 = WS_CLIENT1.resolve("notes.txt");
    private static final Path NOTES2 = WS_CLIENT2.resolve("notes.txt");

    // =========================================================================
    // 1. In-process TCP integration tests (run seamlessly in any environment)
    // =========================================================================

    @Test
    void fullCollaborativeWorkflowOverTcp() throws Exception {
        TcpServer server = new TcpServer(0);
        Thread serverThread = Thread.ofVirtual().start(server::start);

        try (TestTcpClient alice = new TestTcpClient(server.getPort());
             TestTcpClient bob = new TestTcpClient(server.getPort())) {

            // Alice creates room and pushes initial content
            String roomCode = alice.send("CREATE notes.txt").substring(3).trim();
            assertEquals(5, roomCode.length());

            String init = "[{\"type\":\"INSERT\",\"pos\":0,\"size\":0,\"lines\":[\"alpha\",\"beta\"]}]";
            String hashV1 = alice.send("PUSH 0 " + init).substring(3).trim();

            // Bob joins and verifies state
            assertTrue(bob.send("JOIN " + roomCode).startsWith("OK notes.txt " + hashV1));
            assertEquals("UP_TO_DATE", bob.send("PULL " + hashV1));

            // Alice edits -> v2
            String aliceEdit = "[{\"type\":\"CHANGE\",\"pos\":1,\"size\":1,\"lines\":[\"beta-v2\"]}]";
            String hashV2 = alice.send("PUSH " + hashV1 + " " + aliceEdit).substring(3).trim();

            // Bob attempts concurrent edit on v1 -> rejected with conflict
            String bobEdit = "[{\"type\":\"CHANGE\",\"pos\":1,\"size\":1,\"lines\":[\"beta-bob\"]}]";
            assertTrue(bob.send("PUSH " + hashV1 + " " + bobEdit).startsWith("ERROR 4 OUTDATED_CHECKSUM " + hashV2));

            // Bob pulls v2, then pushes v3
            assertTrue(bob.send("PULL " + hashV1).startsWith("SYNC " + hashV2));
            String bobNew = "[{\"type\":\"INSERT\",\"pos\":2,\"size\":0,\"lines\":[\"gamma\"]}]";
            String hashV3 = bob.send("PUSH " + hashV2 + " " + bobNew).substring(3).trim();

            // Alice pulls v3
            assertTrue(alice.send("PULL " + hashV2).startsWith("SYNC " + hashV3));

            // Clean teardown
            assertEquals("OK", alice.send("LEAVE"));
            assertEquals("BYE", alice.send("QUIT"));
            assertEquals("BYE", bob.send("QUIT"));
        } finally {
            server.stop();
            serverThread.join(2000);
        }
    }

    @Test
    void concurrentPushRaceConditionOverRealSockets() throws Exception {
        TcpServer server = new TcpServer(0);
        Thread serverThread = Thread.ofVirtual().start(server::start);

        try (TestTcpClient alice = new TestTcpClient(server.getPort());
             TestTcpClient bob = new TestTcpClient(server.getPort())) {

            String roomCode = alice.send("CREATE race.txt").substring(3).trim();
            String hash0 = alice.send("PUSH 0 [{\"type\":\"INSERT\",\"pos\":0,\"size\":0,\"lines\":[\"init\"]}]").substring(3).trim();
            bob.send("JOIN " + roomCode);

            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch start = new CountDownLatch(1);

            Callable<String> taskA = () -> {
                ready.countDown();
                start.await();
                return alice.send("PUSH " + hash0 + " [{\"type\":\"CHANGE\",\"pos\":0,\"size\":1,\"lines\":[\"Alice\"]}]");
            };

            Callable<String> taskB = () -> {
                ready.countDown();
                start.await();
                return bob.send("PUSH " + hash0 + " [{\"type\":\"CHANGE\",\"pos\":0,\"size\":1,\"lines\":[\"Bob\"]}]");
            };

            try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
                Future<String> futA = pool.submit(taskA);
                Future<String> futB = pool.submit(taskB);

                assertTrue(ready.await(5, TimeUnit.SECONDS));
                start.countDown();

                String resA = futA.get(5, TimeUnit.SECONDS);
                String resB = futB.get(5, TimeUnit.SECONDS);

                boolean oneWon = (resA.startsWith("OK ") && resB.startsWith("ERROR 4 "))
                        || (resB.startsWith("OK ") && resA.startsWith("ERROR 4 "));
                assertTrue(oneWon, "Expected one winner and one conflict: resA=" + resA + ", resB=" + resB);
            }

            assertEquals("BYE", alice.send("QUIT"));
            assertEquals("BYE", bob.send("QUIT"));
        } finally {
            server.stop();
            serverThread.join(2000);
        }
    }

    // =========================================================================
    // 2. Docker Compose live container synchronization
    // =========================================================================

    @Test
    void dockerComposeLiveSyncTest() throws Exception {
        Assumptions.assumeTrue(isDockerAvailable(), "Docker daemon not running; skipping containerized sync test.");
        runDockerComposeWorkflow();
    }

    public static void main(String[] args) throws Exception {
        System.out.println("=== NNLS Docker Compose Live Sync Test ===");
        if (!isDockerAvailable()) {
            System.err.println("[ERROR] Docker daemon is not running. Please start Docker Desktop first.");
            System.exit(1);
        }
        runDockerComposeWorkflow();
    }

    private static void runDockerComposeWorkflow() throws Exception {
        Process c1Proc = null;
        Process c2Proc = null;

        try {
            // Setup local workspace files
            Files.createDirectories(WS_CLIENT1);
            Files.createDirectories(WS_CLIENT2);
            Files.deleteIfExists(NOTES2);
            Files.write(NOTES1, List.of("Line 1: Hello from Client 1", "Line 2: Shared document"), StandardCharsets.UTF_8);

            // Start compose stack
            runCommand("docker", "compose", "up", "-d", "--build");
            Thread.sleep(3000);

            // Attach to clients
            c1Proc = new ProcessBuilder("docker", "attach", "nnls-client1").start();
            c2Proc = new ProcessBuilder("docker", "attach", "nnls-client2").start();

            var in1 = new BufferedReader(new InputStreamReader(c1Proc.getInputStream(), StandardCharsets.UTF_8));
            var out1 = new BufferedWriter(new OutputStreamWriter(c1Proc.getOutputStream(), StandardCharsets.UTF_8));
            var in2 = new BufferedReader(new InputStreamReader(c2Proc.getInputStream(), StandardCharsets.UTF_8));
            var out2 = new BufferedWriter(new OutputStreamWriter(c2Proc.getOutputStream(), StandardCharsets.UTF_8));

            // Client 1 creates room
            writeLine(out1, "CREATE notes.txt");
            String createRes = readUntil(in1, "Room ", 8000);
            Matcher m = Pattern.compile("Room ([A-Z0-9]{5}) created").matcher(createRes);
            assertTrue(m.find(), "Room code not found in: " + createRes);
            String roomCode = m.group(1);

            // Client 2 joins room
            writeLine(out2, "JOIN " + roomCode);
            readUntil(in2, "Joined room", 8000);
            assertTrue(waitForFile(NOTES2, 5000), "File notes.txt was not created in Client 2 workspace!");

            // Client 1 edits and pushes
            Files.write(NOTES1, List.of("Line 1: Hello from Client 1", "Line 2: Shared document", "Line 3: Synced edit!"), StandardCharsets.UTF_8);
            writeLine(out1, "DIFF");
            readUntil(in1, "delta(s)", 5000);
            writeLine(out1, "PUSH");
            readUntil(in1, "Push successful", 8000);

            // Client 2 pulls and checks sync
            writeLine(out2, "PULL");
            readUntil(in2, "Pulled updates", 8000);
            assertTrue(Files.readAllLines(NOTES2, StandardCharsets.UTF_8).contains("Line 3: Synced edit!"), "Client 2 file out of sync!");

            // Clean exit
            writeLine(out1, "QUIT");
            writeLine(out2, "QUIT");
            Thread.sleep(1000);
            System.out.println(">>> All Docker Compose live synchronization tests PASSED! <<<");

        } finally {
            if (c1Proc != null) c1Proc.destroyForcibly();
            if (c2Proc != null) c2Proc.destroyForcibly();
            runCommand("docker", "compose", "down");
        }
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    private static boolean isDockerAvailable() {
        try {
            return new ProcessBuilder("docker", "info").start().waitFor() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    private static void writeLine(BufferedWriter writer, String line) throws IOException {
        writer.write(line + "\n");
        writer.flush();
    }

    private static String readUntil(BufferedReader reader, String needle, long timeoutMs) throws IOException {
        long start = System.currentTimeMillis();
        StringBuilder sb = new StringBuilder();
        while (System.currentTimeMillis() - start < timeoutMs) {
            if (reader.ready()) {
                String line = reader.readLine();
                if (line != null) {
                    sb.append(line).append("\n");
                    if (line.contains(needle)) return line.trim();
                }
            } else {
                try { Thread.sleep(100); } catch (InterruptedException ignored) {}
            }
        }
        throw new IOException("Timeout waiting for '" + needle + "'. Output received:\n" + sb);
    }

    private static boolean waitForFile(Path path, long timeoutMs) {
        long start = System.currentTimeMillis();
        while (System.currentTimeMillis() - start < timeoutMs) {
            if (Files.exists(path)) return true;
            try { Thread.sleep(200); } catch (InterruptedException ignored) {}
        }
        return false;
    }

    private static void runCommand(String... cmd) throws Exception {
        Process p = new ProcessBuilder(cmd).start();
        if (p.waitFor() != 0) throw new RuntimeException("Command failed: " + String.join(" ", cmd));
    }

    private static final class TestTcpClient implements AutoCloseable {
        private final Socket socket;
        private final BufferedReader in;
        private final BufferedWriter out;

        TestTcpClient(int port) throws IOException {
            this.socket = new Socket("127.0.0.1", port);
            this.socket.setSoTimeout(5000);
            this.in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            this.out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
        }

        String send(String line) throws IOException {
            out.write(line + '\n');
            out.flush();
            return in.readLine();
        }

        @Override
        public void close() throws IOException {
            socket.close();
        }
    }
}
