package ch.heigvd.commands;

import ch.heigvd.client.*;
import picocli.CommandLine;
import picocli.CommandLine.Command;

import javax.naming.Context;
import javax.naming.Name;
import javax.naming.NamingException;
import javax.naming.spi.StateFactory;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.file.Path;
import java.util.Hashtable;
import java.util.regex.Pattern;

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
  protected void validate() {
    if (host == null || host.isBlank()) {
      throw new IllegalArgumentException("Host must not be blank.");
    }

    this.host = host.trim();
  }

  @Override
  protected Integer execute() throws Exception {
    new ClientRepl(new TcpClient(host, port), ClientState::new, System.in, System.out);
    return 0;
  }
}
