package ch.heigvd.commands;

import ch.heigvd.server.RoomManager;
import ch.heigvd.server.RoomRegistry;
import ch.heigvd.server.TcpServer;
import picocli.CommandLine.Command;

@Command(
    name = "server",
    description = "This command configures and launches the NNLS server on a given port with a given number of threads.",
    mixinStandardHelpOptions = true
)
public class ServerCommand extends BaseCommand {
  @Override
  protected Integer execute() throws Exception {
    RoomRegistry registry = new RoomManager();
    try(TcpServer server = new TcpServer(port, registry)){
      server.start();
    }
    return 0;
  }
}
