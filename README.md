# Chess Agent

Chess Agent turns a chess game into a ready-to-record YouTube commentary script.

## What it does

Give Chess Agent a game and tell it which player the video is about. It follows the game, explains the important decisions in clear, engaging language, and produces commentary that can be used as a video voiceover.

The finished script is intended to:

- Introduce the players and set up the game.
- Walk viewers through the key moments and turning points.
- Explain strong moves, missed opportunities, mistakes, and blunders in accessible terms.
- Keep the story focused on the selected player's game.
- Wrap up with the result and a concise summary.

Chess analysis grounds the explanations in the moves and evaluations of the game, so the narration describes what happened rather than inventing moves or outcomes.

## The experience

1. Provide the game in PGN format and choose the player to focus on.
2. Chess Agent reviews the game and identifies its notable moments.
3. Receive a coherent commentary script covering the game, ready to adapt or record for a YouTube video.

## Example

For a game between `daksh-5` and an opponent, the result is a narrated account of the game: the opening context, the key decisions made by each side, how the evaluation changed, and how the game concluded.

The goal is to make chess games easier to turn into informative, engaging videos without requiring the creator to write the commentary from scratch.

## Chess evaluation fields

Each move keeps the original position-graph fields: `evaluationBefore` is Stockfish's score for the position before the played move, `evaluationAfter` is the score for the resulting position, and `evaluationLoss` is their mover-relative difference. These continue to use White-positive pawn values and retain their prior meaning.

Move quality and classification now use an additional matched root-position search. Stockfish searches the root normally, then searches the same root restricted to the actual PGN move with UCI `searchmoves`, using the configured `stockfish.depth`. Both candidate scores are root-position scores, not evaluations of the post-move positions. The additive response fields `bestMoveScore` and `playedMoveScore` are White-positive pawn values; `bestMoveMate` and `playedMoveMate` hold signed mate distances when a search returns a mate score. `matchedMoveLoss` is the best-move score minus the played-move score from the mover's perspective, and is `null` for mate comparisons or unavailable scores. It preserves the raw signed difference, including negative values. A configurable tolerance (`chess.classification.matched-score-tolerance`, default 0.10 pawns) identifies small nonnegative differences as neutral for classification; negative differences are `INCONCLUSIVE`, not evidence that the played move was better. `matchedEvaluationStatus` is `AVAILABLE`, `MATE_COMPARISON`, or `UNAVAILABLE`; `matchedEvaluationDiagnostic` explains unavailable results. A missing matched score is classified as `UNAVAILABLE`, not `GOOD`.

The matched search adds at most one depth-limited search for each distinct root-FEN/played-move pair (duplicates within a game are reused) and runs searches sequentially in the same Stockfish process as the position-graph searches. Each Stockfish operation remains bounded by `stockfish.timeout-ms` (default 120,000 ms), and a complete PGN analysis is capped by `chess.analysis.timeout-ms` (default 600,000 ms). Each operation uses whichever deadline expires first. If the overall deadline expires, the engine process is stopped and the request returns an HTTP 504 Problem Detail instead of partial analysis. Search start, completion, and timeout logs include the search type and position identifier without full FENs. Actual wall-clock cost depends on position complexity and engine hardware; search count is approximately one additional search per played ply.

Matched centipawn loss uses the existing 0.30/1.0/2.0-pawn classification bands. Losses of at least 2.0 are `BLUNDER` only when the mover gives up a configured winning advantage or moves from not-clearly-lost into a clearly losing position; otherwise they remain `MISTAKE`. The position-context values, neutral-score tolerance, and important-moment loss cutoffs are configurable with the `chess.classification.*` properties in `application.properties`. Mate scores are handled separately and are never converted into centipawns.

## Analysis response formats

`POST /api/chess/analyze` accepts the existing `text/plain` PGN or JSON `{"pgn":"..."}` request. By default, one request runs Stockfish once, then generates Gemini YouTube Shorts commentary from that same compact analysis:

```json
{
  "analysis": {
    "pgn": "...",
    "importantMoments": [
      {"ply": 19, "classification": "BLUNDER", "bestMove": "e7e5", "loss": 2.1}
    ]
  },
  "commentaryStatus": "SUCCESS",
  "commentary": {
    "intro": "One brief setup for the game.",
    "commentary": [
      {"ply": 19, "text": "One short sentence capturing the turning point."}
    ],
    "outro": "A concise closing line."
  },
  "commentaryError": null
}
```

Commentary generation failures do not discard chess analysis. In that case, `commentaryStatus` is `FAILED`, `commentary` is `null`, and `commentaryError` contains a safe error message. Use `?detail=true` to request the original detailed analysis response without commentary.

## Gemini commentary

Set the API key in the environment before starting the application:

```bash
export GEMINI_API_KEY="your-api-key"
```

Configure the SDK model and output limit in `application.properties`:

- `gemini.model=gemini-2.5-flash-lite`
- `gemini.response-timeout-ms=60000`
- `gemini.max-output-tokens=1500`

The standalone commentary endpoint remains available for clients that already have a compact analysis response:

`POST /api/chess/commentary`

Example response:

```json
{
  "intro": "A closely fought opening sets up an important turning point.",
  "commentary": [
    {"ply": 19, "text": "This is where the position begins to change."}
  ],
  "outro": "The final position rewards careful planning."
}
```
