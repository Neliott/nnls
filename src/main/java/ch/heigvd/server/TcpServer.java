package ch.heigvd.server;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Multi-threaded TCP server accepting NNLSP client connections and dispatching
 * each connection to a virtual thread running {@link ClientHandler}.
 */
public class TcpServer implements AutoCloseable {
    private final RoomRegistry roomRegistry;
    private final ServerSocket serverSocket;
    private final ExecutorService executor;

    /**
     * Creates a server bound to {@code port} backed by a default {@link RoomManager}.
     *
     * @param port TCP port to listen on ({@code 0} for an ephemeral port)
     * @throws IOException if opening the server socket fails
     */
    public TcpServer(int port) throws IOException {
        this(port, new RoomManager());
    }

    /**
     * Creates a server bound to {@code port} using the given {@link RoomRegistry}.
     *
     * @param port         TCP port to listen on ({@code 0} for an ephemeral port)
     * @param roomRegistry shared room registry for client sessions
     * @throws IOException          if opening the server socket fails
     * @throws NullPointerException if {@code roomRegistry} is {@code null}
     */
    public TcpServer(int port, RoomRegistry roomRegistry) throws IOException {
        this.roomRegistry = Objects.requireNonNull(roomRegistry, "roomRegistry must not be null");
        this.serverSocket = new ServerSocket(port);
        this.executor = Executors.newVirtualThreadPerTaskExecutor();
    }

    /**
     * Returns the local port the server socket is bound to.
     *
     * @return the bound TCP port number
     */
    public int getPort() {
        return serverSocket.getLocalPort();
    }

    /**
     * Starts accepting incoming TCP connections until {@link #stop()} is called.
     *
     * @throws RuntimeException if an unexpected error occurs while accepting connections
     */
    public void start() {
        try (serverSocket) {
            while (!serverSocket.isClosed()) {
                Socket clientSocket = serverSocket.accept();
                executor.execute(new ClientHandler(clientSocket, this.roomRegistry));
            }
        } catch (Exception e) {
            if (!serverSocket.isClosed()) {
                executor.shutdownNow();
                throw new RuntimeException("Error starting server: " + e.getMessage(), e);
            }
        }
    }

    /**
     * Closes the server socket and shuts down the client executor.
     *
     * @throws IOException if closing the server socket fails
     */
    public void stop() throws IOException {
        serverSocket.close();
        executor.shutdown();
        try {
            if (!executor.awaitTermination(10, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Closes this server by delegating to {@link #stop()}.
     *
     * @throws IOException if closing the server socket fails
     */
    @Override
    public void close() throws IOException {
        stop();
    }
}
