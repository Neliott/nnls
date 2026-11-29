package ch.heigvd.client;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/**
 * TCP implementation of {@link ClientTransport} communicating with the NNLSP server
 * using UTF-8, {@code \n}-delimited single-line frames.
 */
public class TcpClient implements ClientTransport {
    private final String host;
    private final int port;

    private Socket socket;
    private BufferedReader in;
    private BufferedWriter out;

    /**
     * Creates a TCP client targeting the given server host and port.
     *
     * @param host server hostname or IP address
     * @param port server TCP port (1–65535)
     * @throws NullPointerException     if {@code host} is {@code null}
     * @throws IllegalArgumentException if {@code host} is blank or {@code port} is out of range
     */
    public TcpClient(String host, int port) {
        this.host = Objects.requireNonNull(host, "host must not be null");
        if (host.isBlank()) {
            throw new IllegalArgumentException("host must not be blank");
        }
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("port must be between 1 and 65535: " + port);
        }
        this.port = port;
    }

    /**
     * Opens the TCP connection and initializes UTF-8 reader and writer streams.
     *
     * @throws IOException if connecting to the server or opening streams fails
     */
    @Override
    public void connect() throws IOException {
        if (isConnected()) {
            return;
        }
        Socket s = new Socket(host, port);
        try {
            this.in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            this.out = new BufferedWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8));
            this.socket = s;
        } catch (IOException e) {
            try {
                s.close();
            } catch (IOException ignored) {
            }
            throw e;
        }
    }

    /**
     * Sends a single {@code \n}-terminated request line and waits for one response line.
     *
     * @param request single-line NNLSP request (must not contain {@code \n} or {@code \r})
     * @return the server's response line without trailing newline, or {@code null} on EOF
     * @throws IOException              if the client is not connected or an I/O error occurs
     * @throws NullPointerException     if {@code request} is {@code null}
     * @throws IllegalArgumentException if {@code request} contains raw newline characters
     */
    @Override
    public String sendRequest(String request) throws IOException {
        Objects.requireNonNull(request, "request must not be null");
        if (request.contains("\n") || request.contains("\r")) {
            throw new IllegalArgumentException("request must not contain raw newline characters");
        }
        if (!isConnected()) {
            throw new IOException("Not connected to server");
        }
        out.write(request);
        out.write('\n');
        out.flush();
        return in.readLine();
    }

    /**
     * Returns whether the underlying TCP socket is currently open and connected.
     *
     * @return {@code true} if connected and not closed
     */
    @Override
    public boolean isConnected() {
        return socket != null && socket.isConnected() && !socket.isClosed();
    }

    /**
     * Closes the underlying socket and streams, releasing all resources.
     *
     * @throws IOException if closing the socket fails
     */
    @Override
    public void close() throws IOException {
        try {
            if (socket != null) {
                socket.close();
            }
        } finally {
            socket = null;
            in = null;
            out = null;
        }
    }
}
