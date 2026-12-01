package ch.heigvd.client;

import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

/** Unit tests for {@link TcpClient} using a minimal stub {@link ServerSocket}. */
class TcpClientTest {

    @Test
    void connectsSendsRequestsHandlesEofAndCloses() throws Exception {
        try (ServerSocket server = new ServerSocket(0)) {
            Thread serverThread = Thread.ofVirtual().start(() -> {
                try (Socket client = server.accept();
                     BufferedReader in = new BufferedReader(new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8));
                     BufferedWriter out = new BufferedWriter(new OutputStreamWriter(client.getOutputStream(), StandardCharsets.UTF_8))) {
                    String line = in.readLine();
                    out.write("ECHO " + line + '\n');
                    out.flush();
                    in.readLine();
                } catch (IOException ignored) {
                }
            });

            try (TcpClient client = new TcpClient("127.0.0.1", server.getLocalPort())) {
                assertFalse(client.isConnected());
                assertThrows(IOException.class, () -> client.sendRequest("PING"));

                client.connect();
                assertTrue(client.isConnected());
                assertEquals("ECHO PING", client.sendRequest("PING"));
                assertNull(client.sendRequest("AFTER_EOF"));

                client.close();
                assertFalse(client.isConnected());
            } finally {
                serverThread.join(2000);
            }
        }
    }

    @Test
    void rejectsInvalidArguments() {
        assertThrows(NullPointerException.class, () -> new TcpClient(null, 4242));
        assertThrows(IllegalArgumentException.class, () -> new TcpClient("  ", 4242));
        assertThrows(IllegalArgumentException.class, () -> new TcpClient("127.0.0.1", 0));

        TcpClient client = new TcpClient("127.0.0.1", 4242);
        assertThrows(IllegalArgumentException.class, () -> client.sendRequest("CREATE a\nb"));
    }
}
