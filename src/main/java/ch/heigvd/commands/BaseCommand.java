package ch.heigvd.commands;

import picocli.CommandLine;

import java.io.IOException;
import java.util.concurrent.Callable;

/**
 * Base class for all CLI subcommands, implementing the Template Method pattern
 * for standardized error, validation, and exception handling across commands.
 */
public abstract class BaseCommand implements Callable<Integer> {

  @CommandLine.Option(
          names = {"-p", "--port"},
          defaultValue = "4242",
          description = "NNLS Server port to connect to as a client and to expose as the server."
  )
  protected int port;

  @Override
  public Integer call() {
    int exitCode = 1;
    try {
      exitCode = execute();
    } catch (IllegalArgumentException e) {
      System.err.println("Error: " + e.getMessage());
    } catch (IOException e) {
      System.err.println("Error: IO error: " + e.getMessage());
    }catch (RuntimeException e) {
      System.err.println("Error: Connection error: " + e.getMessage());
    }catch (Exception e) {
      System.err.println("Error: Unexpected error: " + e.getMessage());
    }

    return exitCode;
  }

  /**
   * Executes the command logic. Subclasses implement this method without needing
   * to catch exceptions.
   *
   * @return exit code (0 for success, non-zero for error)
   * @throws Exception if an error occurs during execution
   */
  protected abstract Integer execute() throws Exception;
}
