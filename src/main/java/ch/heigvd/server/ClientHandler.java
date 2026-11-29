package ch.heigvd.server;

import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * Handles a single client TCP connection, routing UTF-8 line-framed NNLSP requests
 * to a dedicated {@link ServerSession}.
 */
public class ClientHandler implements Runnable {
    private final Socket socket;
    private final ServerSession session;

    /**
     * Creates a handler for the connected client socket.
     *
     * @param socket       connected client TCP socket
     * @param roomRegistry shared registry used by the client's {@link ServerSession}
     * @throws NullPointerException if {@code roomRegistry} is {@code null}
     */
    public ClientHandler(Socket socket, RoomRegistry roomRegistry) {
        this.socket = socket;
        this.session = new ServerSession(roomRegistry);
    }

    /**
     * Reads newline-delimited commands from the client until EOF, {@code QUIT}, or I/O error,
     * ensuring both socket and session are closed on exit.
     */
    @Override
    public void run() {
        try (
                socket;
                session;
                BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                BufferedWriter out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8))
        ) {
            String line;
            while ((line = in.readLine()) != null) {
                String answer = session.handleMessage(line);
                if (answer == null) {
                    continue;
                }
                out.write(answer + '\n');
                out.flush();
                if ("BYE".equals(answer)) {
                    break;
                }
            }
        } catch (IOException ignored) {
        }
    }
}
