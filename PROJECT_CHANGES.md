# Project Changes

## 2026-11-27

- **Cleaned up Maven dependencies:** Removed the duplicate `chesslib` entry and unused Spring AI dependency management, commented-out Spring AI starters, and Lombok configuration. This keeps the build aligned with libraries the code actually uses.
- **Made runtime settings configurable:** The server port, Stockfish executable, engine depth, engine timeout, and configured player can now be supplied through environment variables. This removes the hard-coded Windows executable path and makes deployment across operating systems practical.
- **Hardened Stockfish communication:** Each game analysis now uses one Stockfish process for all requested positions. Engine output is read asynchronously with bounded response waits, malformed/closed engine output is surfaced as an error, and processes are cleaned up after success or failure.
- **Improved PGN processing:** Handles nested variations, brace and semicolon comments, NAGs, move numbers, and move annotations. PGNs with a FEN starting position are parsed and replayed from that position; empty movetext and unclosed comments/variations are rejected.
- **Corrected side-to-move handling:** Evaluation perspective and player-move selection are based on each position's FEN rather than assuming every game starts with White to move. This also supports games starting from a black-to-move FEN.
- **Clarified the HTTP API:** Kept the existing `text/plain` endpoint and added JSON request support using `ChessAnalysisRequest`. Invalid PGN and player mismatch errors now return HTTP 400 problem details.
- **Added focused tests:** Covers PGN comments and nested variations, FEN starting positions, empty movetext, and evaluation perspectives for a game starting with Black to move.

## Validation

- `git diff --check` passes.
- Maven tests could not be run in the current environment: the repository has no `mvnw` executable, and no Java runtime is installed.
