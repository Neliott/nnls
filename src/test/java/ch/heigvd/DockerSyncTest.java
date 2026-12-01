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

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-End integration tests covering in-memory TCP workflows,
 * concurrency conflict detection, and live Docker Compose synchronization.
 */
public class DockerSyncTest {

    private static final Path WS_CLIENT1 = Paths.get("workspace", "client1");
    private static final Path WS_CLIENT2 = Paths.get("workspace", "client2");
    private static final Path NOTES1 = WS_CLIENT1.resolve("notes.txt");
    private static final Path NOTES2 = WS_CLIENT2.resolve("notes.txt");

    // =========================================================================
    // 1. In-process TCP Integration Tests
    // =========================================================================

    @Test
    void fullCollaborativeWorkflowOverTcp() throws Exception {
        TcpServer server = new TcpServer(0);
        Thread serverThread = Thread.ofVirtual().start(server::start);

        try (TestTcpClient alice = new TestTcpClient(server.getPort());
             TestTcpClient bob = new TestTcpClient(server.getPort())) {

            String roomCode = alice.send("CREATE notes.txt").substring(3).trim();
            assertEquals(5, roomCode.length());

            String hashV1 = alice.send("PUSH 0 [{\"type\":\"INSERT\",\"pos\":0,\"size\":0,\"lines\":[\"L1\",\"L2\"]}]").substring(3).trim();
            assertTrue(bob.send("JOIN " + roomCode).startsWith("OK notes.txt " + hashV1));
            assertEquals("UP_TO_DATE", bob.send("PULL " + hashV1));

            // Alice edits -> v2
            String hashV2 = alice.send("PUSH " + hashV1 + " [{\"type\":\"CHANGE\",\"pos\":1,\"size\":1,\"lines\":[\"L2-v2\"]}]").substring(3).trim();

            // Bob conflict on outdated v1 -> rejected
            assertTrue(bob.send("PUSH " + hashV1 + " [{\"type\":\"CHANGE\",\"pos\":1,\"size\":1,\"lines\":[\"L2-bob\"]}]").startsWith("ERROR 4 OUTDATED_CHECKSUM " + hashV2));

            // Bob pulls v2, then pushes v3
            assertTrue(bob.send("PULL " + hashV1).startsWith("SYNC " + hashV2));
            String hashV3 = bob.send("PUSH " + hashV2 + " [{\"type\":\"INSERT\",\"pos\":2,\"size\":0,\"lines\":[\"L3\"]}]").substring(3).trim();
            assertTrue(alice.send("PULL " + hashV2).startsWith("SYNC " + hashV3));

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
    // 2. Docker Compose Live Sync Test
    // =========================================================================

    @Test
    void dockerComposeLiveSyncTest() throws Exception {
        Assumptions.assumeTrue(isDockerAvailable(), "Docker daemon not running; skipping container test.");
        runDockerComposeWorkflow();
    }

    public static void main(String[] args) throws Exception {
        if (!isDockerAvailable()) {
            System.err.println("[ERROR] Docker daemon is not running.");
            System.exit(1);
        }
        runDockerComposeWorkflow();
    }

    private static void runDockerComposeWorkflow() throws Exception {
        System.out.println("[E2E] Preparing workspaces and launching Docker Compose...");
        List<String> initialLines = List.of("Hello world from client 1!", "This is a collaborative document.", "Line 3");
        try {
            Files.createDirectories(WS_CLIENT1);
            Files.createDirectories(WS_CLIENT2);
            Files.deleteIfExists(NOTES2);
            writeWorkspaceFile(NOTES1, initialLines);

            runCommand("docker", "compose", "up", "-d", "--build");
            Thread.sleep(2000);

            System.out.println("[E2E] Connecting to client containers...");
            try (var c1 = new ContainerClient("nnls-client1");
                 var c2 = new ContainerClient("nnls-client2")) {

                System.out.println("[E2E] Client 1 creating room...");
                c1.send("CREATE notes.txt");
                String roomCode = c1.readUntil("Room ").replaceAll(".*Room ([A-Z0-9]{5}) created.*", "$1");

                System.out.println("[E2E] Client 2 joining room " + roomCode + "...");
                c2.send("JOIN " + roomCode);
                c2.readUntil("Joined room");
                assertTrue(waitForFile(NOTES2, 5000), "File notes.txt not created in Client 2 workspace!");

                System.out.println("[E2E] Client 1 pushing edits and Client 2 pulling updates...");
                writeWorkspaceFile(NOTES1, List.of("Line 1: Hello from Client 1", "Line 2: Shared document", "Line 3: Synced edit!"));
                c1.send("PUSH");
                c1.readUntil("Push successful");

                c2.send("PULL");
                c2.readUntil("Pulled updates");
                assertTrue(Files.readAllLines(NOTES2, StandardCharsets.UTF_8).contains("Line 3: Synced edit!"), "Client 2 out of sync!");

                // Simulate conflict: both edit concurrently from the same baseline
                System.out.println("[E2E] Simulating concurrent conflict...");
                writeWorkspaceFile(NOTES1, List.of("Line 1: Hello from Client 1", "Line 2: Server version by Client 1"));
                c1.send("PUSH");
                c1.readUntil("Push successful");

                writeWorkspaceFile(NOTES2, List.of("Line 1: Hello from Client 1", "Line 2: Conflicting edit by Client 2"));
                c2.send("PUSH");
                c2.readUntil("Conflict detected");

                // Resolve conflict: accept remote version (option 1)
                c2.send("1");
                c2.readUntil("Accepted remote version");
                assertTrue(Files.readAllLines(NOTES2, StandardCharsets.UTF_8).contains("Line 2: Server version by Client 1"), "Client 2 did not adopt remote version!");
                System.out.println("[E2E] Conflict detected and resolved successfully!");
            }
        } finally {
            System.out.println("[E2E] Tearing down Docker Compose...");
            writeWorkspaceFile(NOTES1, initialLines);
            Files.deleteIfExists(NOTES2);
            runCommand("docker", "compose", "down");
        }
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    private static boolean isDockerAvailable() {
        try {
            return new ProcessBuilder("docker", "info")
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start().waitFor(3, TimeUnit.SECONDS);
        } catch (Exception e) {
            return false;
        }
    }

    private static void runCommand(String... cmd) throws Exception {
        Process p = new ProcessBuilder(cmd)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start();
        if (!p.waitFor(60, TimeUnit.SECONDS) || p.exitValue() != 0) {
            p.destroyForcibly();
            throw new RuntimeException("Command failed: " + String.join(" ", cmd));
        }
    }

    // Deletes before writing to reclaim ownership on Linux if previously created by a root container
    private static void writeWorkspaceFile(Path path, List<String> lines) throws IOException {
        Files.deleteIfExists(path);
        Files.write(path, lines, StandardCharsets.UTF_8);
        try { Thread.sleep(200); } catch (InterruptedException ignored) {}
    }

    private static boolean waitForFile(Path path, long timeoutMs) {
        long start = System.currentTimeMillis();
        while (System.currentTimeMillis() - start < timeoutMs) {
            if (Files.exists(path)) return true;
            try { Thread.sleep(150); } catch (InterruptedException ignored) {}
        }
        return false;
    }

    private static class ContainerClient implements AutoCloseable {
        final Process process;
        final BufferedReader in;
        final BufferedWriter out;

        ContainerClient(String container) throws IOException {
            this.process = new ProcessBuilder("docker", "attach", container).start();
            this.in = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
            this.out = new BufferedWriter(new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8));
        }

        void send(String cmd) throws IOException {
            out.write(cmd + "\n");
            out.flush();
        }

        String readUntil(String needle) throws IOException {
            String line;
            while ((line = in.readLine()) != null) {
                if (line.contains(needle)) return line.trim();
            }
            throw new IOException("EOF before finding: " + needle);
        }

        @Override
        public void close() {
            try { send("QUIT"); } catch (Exception ignored) {}
            process.destroyForcibly();
        }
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
