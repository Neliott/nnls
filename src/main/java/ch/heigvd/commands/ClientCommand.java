package ch.heigvd.commands;

import ch.heigvd.client.*;
import picocli.CommandLine;
import picocli.CommandLine.Command;

import java.io.IOException;

@Command(
        name = "client",
        description = "This command connects the application to the server, using given host and port, and launches the NNLS client REPL.",
    mixinStandardHelpOptions = true
)
public class ClientCommand extends BaseCommand {

  @CommandLine.Option(
          names = {"-H", "--host"},
          required = true,
          description = "Host name of the NNLS server to connect to."
  )
  protected String host;

  @Override
  protected Integer execute() throws IOException {
    try(ClientTransport transport = new TcpClient(host, port)) {
      new ClientRepl(transport, ClientState::new, System.in, System.out).start();
    }
    return 0;
  }
}
