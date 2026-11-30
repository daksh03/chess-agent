# Chess Agent

A Spring Boot REST API that analyzes a chess game from PGN and returns structured move evaluations. It is intended to provide the chess-analysis foundation for a YouTube commentary generator. **LLM integration and generated commentary are not implemented yet**; the current endpoint returns analysis JSON only.

## Requirements

- Java 21
- Maven 3.9+
- Stockfish installed and executable on the machine running the application

## Configure Stockfish

Update `src/main/resources/application.properties` to point `stockfish.path` at the Stockfish executable for your operating system:

```properties
server.port=5231
stockfish.path=/absolute/path/to/stockfish
stockfish.depth=18
chess.player-name=daksh-5
```

The checked-in path currently points to a Windows executable. It will not run as-is on macOS or Linux. Install a native Stockfish build and set the path to its executable. Ensure the file has execute permission on Unix-like systems.

`stockfish.depth` controls the engine search depth. Higher values can improve analysis but make requests slower. Stockfish communication has a 120-second per-response timeout by default.

## Build and run

From the project root:

```bash
mvn test
mvn spring-boot:run
```

The API starts at `http://localhost:5231` by default. To package a runnable JAR:

```bash
mvn package
java -jar target/chess.agent-0.0.1-SNAPSHOT.jar
```

## Analyze a game

Send a PGN as plain text:

```bash
curl -X POST http://localhost:5231/api/chess/analyze \
  -H 'Content-Type: text/plain' \
  --data-binary '[White "daksh-5"]
[Black "Opponent"]
[Result "1-0"]

1. e4 e5 2. Nf3 Nc6 1-0'
```

JSON requests are also supported:

```bash
curl -X POST http://localhost:5231/api/chess/analyze \
  -H 'Content-Type: application/json' \
  -d '{"pgn":"[White \"daksh-5\"]\n[Black \"Opponent\"]\n[Result \"*\"]\n\n1. e4 e5 2. Nf3 Nc6 *"}'
```

The `White` or `Black` PGN header must match `chess.player-name` (case-insensitive). The server uses this setting to select important moments for that player.

## Response

The endpoint returns JSON with game metadata and two move-analysis lists:

- `moves`: analysis for each played move.
- `importantMoments`: up to 10 notable moves made by the configured player, ordered by game position.

Each move includes the played move, Stockfish's best move for the position before it, FEN positions before and after the move, evaluations before and after, evaluation loss, and a classification such as `GOOD`, `INACCURACY`, `MISTAKE`, `BLUNDER`, or `BRILLIANT`.

Evaluations are in pawn units from the perspective of the player who made that move. The `moveNumber` field currently counts individual half-moves (plies), starting at 1; it is not the conventional full-turn number where White's first move is move 1 and Black's reply is also move 1.

Invalid or empty PGN and a configured player not found in the PGN return HTTP 400 problem details. Failures communicating with Stockfish are reported as server errors.

## How it works

1. `ChessController` accepts the PGN and calls `ChessAnalysisService`.
2. `PgnService` extracts the moves and metadata, handles comments and variations, and honors a PGN `FEN` starting position.
3. `ChessAnalysisService` builds the positions before and after moves and asks `StockfishService` to evaluate them in one engine session.
4. The analysis service compares evaluations, classifies each move, selects important moments for the configured player, and builds the response.

## Project layout

```text
src/main/java/com/dakshcontent/chess/agent/
├── Application.java
├── controller/       # REST endpoint and HTTP error mapping
├── dto/              # API request and response records
└── service/          # PGN parsing, chess analysis, and Stockfish integration
src/main/resources/
└── application.properties
src/test/java/        # Context, PGN parsing, and analysis tests
```

## Current scope and next step

The current service ends after chess analysis. It does not yet create a YouTube-ready narration script. The next integration step is to add Spring AI and an LLM provider, define the desired script style/format, pass structured analysis to a commentary service, and include the generated script in the API response. Keep provider credentials in environment-specific secret configuration rather than committing them to this repository.
