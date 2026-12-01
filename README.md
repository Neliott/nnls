# DAI - Practical Work 2: NNLS (Not Live Share)

## Description

NNLS is a client-server network application providing collaborative text file synchronization across multiple users organized into virtual rooms. Instead of retransmitting entire documents on every edit, the client calculates and sends incremental line diffs (`INSERT`, `DELETE`, `CHANGE`), while the central server handles concurrent updates and ensures document consistency via SHA-256 checksum validation.

The full protocol specification is documented in [PROTOCOL.md](PROTOCOL.md).

### Authors
* Eliott JAQUIER
* Shanshe GUNDISHVILI
* Aurélien DEVAUD

---

## Build Instructions

```sh
# Clone repository
git clone https://github.com/Neliott/nnls.git
cd nnls

# Build the executable JAR and run tests
./mvnw clean package
```

The executable JAR is generated under `target/nnls-1.0-SNAPSHOT.jar`.

---

## Usage

```sh
java -jar target/nnls-1.0-SNAPSHOT.jar [GLOBAL OPTIONS] [COMMAND] [COMMAND OPTIONS]
```

### Global Options

* `-h`, `--help`: Display usage and help message.
* `-V`, `--version`: Print application version.

### Subcommands

#### 1.`client`
This subcommand connects the application to the server, using given host and port, and launches the NNLS client REPL.

* `-H`, `--host <string>`: *(Required)* Host name of the NNLS server to connect to.
* `-p`, `--port <integer>`: *(Optional)* Port of the NNLS server to connect to.

#### 2. `server`
This subcommand configures and launches the NNLS server on a given port.

* `-p`, `--port <integer>`: *(Optional)* NNLS Server port to expose as the server.

---

## Running Tests

```sh
# Run unit and protocol tests
./mvnw test

# Run Docker Compose end-to-end sync test
./mvnw test -Dtest=DockerSyncTest
```

---

## Docker

### Build the Image

Since the `Dockerfile` packages the compiled JAR directly, build the project with Maven first:

```sh
./mvnw clean package
docker build -t nnls .
```

To target a specific processor architecture (for example, `linux/amd64` from an Apple Silicon Mac):

```sh
docker build --platform linux/amd64 -t nnls .
```

### Publish to GitHub Container Registry (`ghcr.io`)

1. **Create a token** on GitHub: **Settings** > **Developer settings** > **Personal access tokens** > **Tokens (classic)**, with the `write:packages` scope.
2. **Log in, tag (in lowercase), and push:**

```sh
docker login ghcr.io -u <username>
docker tag nnls ghcr.io/<username>/nnls:1.0
docker push ghcr.io/<username>/nnls:1.0
```

Or build and push a multi-architecture image directly with `buildx`:

```sh
docker buildx build --platform linux/amd64,linux/arm64 -t ghcr.io/<username>/nnls:1.0 --push .
```

3. **Make the package public** on GitHub (`https://github.com/<username>?tab=packages` > **Package settings** > **Danger Zone** > **Change visibility** > **Public**) so anyone can pull and run it.

### Alternative: Pull Latest CI Images (`main` / `develop`)

Every push to `main` or `develop` runs the [CI workflow](.github/workflows/ci.yml), which fails if any JUnit test fails and otherwise publishes the latest multi-architecture Docker image to GHCR (as well as the `nnls-jar` build artifact in GitHub Actions):

```sh
# Latest image from main (also tagged :main)
docker pull ghcr.io/neliott/nnls:latest
docker run --rm ghcr.io/neliott/nnls:latest

# Latest image from develop
docker pull ghcr.io/neliott/nnls:develop
docker run --rm ghcr.io/neliott/nnls:develop
```

You can also use `ghcr.io/neliott/nnls:main` or `ghcr.io/neliott/nnls:develop` in [compose.yaml](compose.yaml) instead of `ghcr.io/neliott/nnls:latest`.

### Run Server and Clients with Docker (`docker run`)

Run the server and clients standalone with Docker (without Docker Compose):

```sh
# Start the server on port 4242
docker run --rm -p 4242:4242 ghcr.io/neliott/nnls:latest server -p 4242

# Start a client on macOS / Windows (Docker Desktop)
docker run --rm -it -v "$(pwd):/workspace" -w /workspace ghcr.io/neliott/nnls:latest client -H host.docker.internal -p 4242

# Start a client on Linux
docker run --rm -it --network host -v "$(pwd):/workspace" -w /workspace ghcr.io/neliott/nnls:latest client -H localhost -p 4242
```

### Run Server and Clients with Docker Compose

An example Compose configuration is provided in [compose.yaml](compose.yaml) (starting a `server` and two interactive `client` containers with local workspaces):

```sh
docker compose up -d --build
docker attach nnls-client1   # Terminal 1 (REPL): CREATE notes.txt
docker attach nnls-client2   # Terminal 2 (REPL): JOIN <roomCode>
docker compose down
```

---

## Contributing

Please read [CONTRIBUTING.md](CONTRIBUTING.md) for details on code style, commit conventions, and our workflow.

### Commit Message Guidelines

We strictly follow the [Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/) specification:

```text
<type>(<scope>): <description>
```

Common types:
* `feat`: A new feature
* `fix`: A bug fix
* `docs`: Documentation changes
* `style`: Formatting, missing semicolons, etc.
* `refactor`: Code refactoring without behavioral changes
* `test`: Adding or updating tests
* `chore`: Build tasks, dependency updates, configuration

---

## Dependencies

Network communication uses only the standard Java classes from the course (`java.net.Socket`, `java.net.ServerSocket`, `java.io.*`, `java.util.concurrent.*`). External Maven dependencies in [pom.xml](pom.xml) are used solely for CLI parsing, diff computation, serialization, and testing:

* **[picocli](https://picocli.info/)** (`info.picocli:picocli:4.7.7`): Command-line parsing, subcommands (`server`, `client`), options (`-H`, `-p`), and `--help`/`--version` output.
* **[java-diff-utils](https://github.com/java-diff-utils/java-diff-utils)** (`io.github.java-diff-utils:java-diff-utils:4.18`): Computes line-by-line document diffs (`INSERT`, `DELETE`, `CHANGE`).
* **[Gson](https://github.com/google/gson)** (`com.google.code.gson:gson:2.15.0`): Compact single-line JSON serialization and deserialization of `NetworkDelta` payloads.
* **[JUnit 5](https://junit.org/junit5/)** (`org.junit.jupiter:junit-jupiter:5.12.0`, `test` scope): Unit and protocol testing.

---

## Sources

* CLI unit test harness (`CliUnitTest`, `TestUtils`) adapted from our PW1 repository: [Neliott/dai-pw1](https://github.com/Neliott/dai-pw1).
* Official [Gson Javadoc](https://javadoc.io/static/com.google.code.gson/gson/2.8.5/com/google/gson/Gson.html) and [java-diff-utils](https://github.com/java-diff-utils/java-diff-utils) documentation.
* AI tools (Claude / Gemini) were used for documentation review, test drafting assistance, and code quality checks.
