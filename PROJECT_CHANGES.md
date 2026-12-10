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

## 2026-12-03 — Evaluation and important-moment corrections

- **Problems identified:** Stockfish UCI `cp` and `mate` scores are side-to-move-relative. The existing code converted them to White's perspective, then converted them again to the mover's perspective before returning them. Its centipawn loss algebra was correct, but response evaluations were not consistently White-relative. Mate scores were also encoded as artificial values near `100000`, divided into pawn units, and subtracted as if they were centipawns. This could create false losses around `1004.92`. Terminal positions were not identified before requiring an engine evaluation.
- **Evaluation changes:** Added `ChessEvaluation` to retain centipawn and mate scores as distinct types, normalize both to White's perspective, and represent checkmate and stalemate explicitly. `evaluationBefore` and `evaluationAfter` are now White-relative pawn values; mate positions return `null` for ordinary pawn evaluation and loss, with separate signed `mateBefore`/`mateAfter` and position-status fields.
- **Classification changes:** Centralized the existing 0.30, 1.0, 2.0, 0.05, 1.5, and 0.50 thresholds in `MoveEvaluationService`; the numerical thresholds and existing centipawn classifications were preserved. Loss is computed using the requested White/Black formula, and the prior position-based blunder rules now consume normalized White evaluations converted to the mover's perspective. Mate transitions are classified by forced-mate outcomes and distances rather than fabricated centipawn values; terminal checkmate and stalemate are handled separately.
- **Important-moment changes:** Selection is prioritized by event severity, retains brilliant moves and forced mates, identifies mate-related tactical turns, groups consecutive significant errors by keeping the strongest representative, avoids duplicate sequence entries, and returns moments in game order.
- **Files changed:** `ChessEvaluation.java`, `MoveEvaluationService.java`, `StockfishService.java`, `ChessAnalysisService.java`, `MoveAnalysis.java`, `ChessAnalysisServiceTests.java`, `MoveEvaluationServiceTests.java`, and `StockfishServiceTests.java`.
- **Tests written:** Added tests for White/Black score normalization and loss calculation, improvements and worsening for both colors, retained classification thresholds including blunders for both colors, CP/mate separation, forced mate, giving up/escaping mate, checkmate and stalemate detection, prioritized/grouped important moments, and a synthetic 43-ply regression reproducing the reported `4.92`-pawn-to-mate transition. No supplied PGN or evaluation fixture for moves 19, 20, 21, 30, 40, 43, 44, 45, and 46 was present in the repository or task files, so the exact game-data regression could not be added.
- **Tests executed:** Targeted evaluation tests passed (16 tests, 0 failures) before the final test additions. One later full-suite attempt exposed a Black-move test fixture that accidentally matched the preserved blunder rule; the fixture was corrected. The final complete `mvn test` suite passed: 24 tests, 0 failures, 0 errors, 0 skipped. The regression test uses a mocked Stockfish result; no real Stockfish binary was available for an engine-process integration test.
- **Impact:** Existing response fields are retained. Evaluation fields now follow the documented White-positive convention; they are nullable where mate scores make ordinary pawn values or loss undefined. Four additive response fields expose mate values and position status. The previous `100000` mate-score approximation is removed.

## 2026-12-03 — Evaluation consistency and important-moment follow-up

- **Problems identified:** Position status distinguished terminal positions from ongoing positions but did not report check when legal moves remained. Important-moment selection filtered to the configured player's moves, merged nearby tactical errors, and capped the output, which could omit relevant opposing moves and turning points such as move 20. Mate classification also treated some moves in an already-lost position as mistakes instead of identifying the opponent's forced-mate continuation.
- **Evaluation and status changes:** Kept Stockfish scores normalized to White's perspective and centipawn loss calculation unchanged. Added explicit `CHECK` status based on chesslib legal moves and king-attack detection; checkmate and stalemate remain terminal states, while a forced-mate score alone does not set either terminal status. Corrected mate-distance comparison to account for the moving side.
- **Classification and moment changes:** Distinguish `MISSED_MATE_ESCAPE`, `FORCED_MATE`, and actual `CHECKMATE`, without assigning a centipawn loss across mate scores or calling every move in a lost position a blunder. Important moments now come directly from the complete move analysis, include significant moves by either player and decisive evaluation reversals, retain exact move records, and deduplicate by move number and played move. Removed the arbitrary moment limit and grouping that discarded distinct move records.
- **Files modified:** `ChessEvaluation.java`, `StockfishService.java`, `MoveEvaluationService.java`, `ChessAnalysisService.java`, `ChessAnalysisServiceTests.java`, `MoveEvaluationServiceTests.java`, `StockfishServiceTests.java`, and this change log.
- **Tests written:** Added tests for check with legal moves, Black's mate-distance handling, mate-escape classification, important-moment inclusion of both colors, tactical turning points, duplicate prevention and exact record reuse. Added a 46-move synthetic regression covering the requested move-number ranges and consistency of evaluations, FENs, mate data, and statuses between consecutive positions. The supplied game data was not present in the repository or task files, so an exact-game regression could not be written.
- **Tests executed:** Targeted `MoveEvaluationServiceTests`, `ChessAnalysisServiceTests`, and `StockfishServiceTests` passed (21 tests, 0 failures). The complete `mvn test` suite passed (26 tests, 0 failures, 0 errors, 0 skipped); `git diff --check` passed.

## 2026-12-03 — Analysis consistency and move validation

- **Change type:** Evaluation, validation, response metadata, and regression coverage.
- **Root causes:** The same FEN was independently searched as a prior move's after-position and the next move's before-position, allowing Stockfish's separate searches to report different scores. Classification used position-specific exceptions that could call large evaluation losses “mistakes” or classify comparable losses differently. The response's legacy `moveNumber` was actually a half-move/ply index, with no explicit full-move number or mover color. PGN and engine moves were not checked against legal moves at the analysis boundary.
- **Changes:** Reuse one Stockfish result for every exact FEN within a game; verify response count, PGN continuity, played-move legality and resulting FEN, and best-move legality. Keep the existing White-perspective normalization and signed loss formulas. Apply centralized loss bands consistently (GOOD below 0.30; INACCURACY from 0.30 to below 1.0; MISTAKE from 1.0 to below 2.0; BLUNDER at 2.0 or above), without rounding before classification. Important-moment policy retains every blunder, mate event and checkmate, mistakes with loss at least 1.0, inaccuracies with loss at least 0.50, and decisive advantage reversals; selected moments remain chronological and deduplicated. Preserve legacy `moveNumber` values and add explicit `plyNumber`, `fullMoveNumber`, and `movingColor` response fields.
- **Affected files:** `ChessAnalysisService.java`, `MoveEvaluationService.java`, `MoveAnalysis.java`, `ChessAnalysisServiceTests.java`, `MoveEvaluationServiceTests.java`, and this log.
- **Tests written:** Added threshold-boundary tests for both colors, unique-FEN request and adjacent evaluation consistency tests, legal Stockfish move validation, FEN continuity checks exercised by synthetic games, and explicit numbering/color assertions. Existing mate, checkmate, normalization, loss-sign and important-moment tests remain in place. The repository has no supplied original PGN; the JSON output alone cannot establish the correctness of its engine evaluations, so no expected Stockfish scores were copied into tests.
- **Tests executed:** The complete `mvn test` suite passed: 29 tests, 0 failures, 0 errors. `git diff --check` passed. No Stockfish executable or original game PGN was present, so Stockfish-process integration and exact-game evaluation comparison were not run; tests use synthetic legal games and controlled Stockfish results.
- **Impact/API:** Existing response fields and `moveNumber` semantics remain unchanged. The new numbering/color fields are additive JSON properties. Invalid/mismatched positions and illegal engine best moves now fail explicitly instead of producing misleading analysis.

## 2026-12-03 — Contextual blunder classification and exact Stockfish scores

- **Change type:** Classification policy correction and Stockfish result validation.
- **Root causes:** The centipawn classifier labeled every loss of at least 2.0 pawns as `BLUNDER`, even when the mover remained clearly winning or was already clearly losing. That overstates practical/game-changing severity. The UCI parser also accepted `lowerbound` and `upperbound` score reports as exact evaluations, which can exaggerate score differences.
- **Changes:** Preserved the existing 0.30/1.0/2.0 loss bands, White-perspective normalization, signed loss math, and separate mate classifications. A loss at/above 2.0 is now `BLUNDER` only when the mover goes from not clearly lost to a clearly losing position, or loses a substantial advantage across the existing ±1.5-pawn boundary; other ≥2.0 losses remain `MISTAKE`. Stockfish scores are accepted only when exact and reported at the configured depth; a missing suitable score is an explicit analysis error rather than a fallback to a bound or shallower result. Depth remains configured as before (default 18).
- **Affected files:** `MoveEvaluationService.java`, `StockfishService.java`, `MoveEvaluationServiceTests.java`, `StockfishServiceTests.java`, and this log.
- **Tests written:** Added symmetric White/Black cases for large losses that preserve a winning position, further worsen an already-lost position, or cross into a losing position; added UCI parser tests for exact, lower-bound, and upper-bound scores. Existing tests cover perspective, loss signs, mate distinctions, and important-moment policy.
- **Tests executed:** Targeted `MoveEvaluationServiceTests`, `StockfishServiceTests`, and `ChessAnalysisServiceTests` passed. The full `mvn test` suite passed: 31 tests, 0 failures, 0 errors. `git diff --check` passed.
- **Impact/limitations:** API shape is unchanged. The contextual policy is deterministic but not statistically calibrated: the original PGN and a labeled real-game corpus are unavailable. No claim is made that depth 18 is sufficient for every position; exact-depth validation prevents silently substituting shallower or bounded scores.

## 2026-12-03 — Classification consistency audit

- **Change type:** Regression tests and classification-pipeline audit; no production behavior change.
- **Findings:** Classifications are contextual, not solely loss-threshold based. The 0.30/1.0/2.0 thresholds are applied to mover-relative loss, but a ≥2.0 loss is labeled `BLUNDER` only when the mover was not already clearly losing and the result is clearly losing or a major advantage reversal; otherwise it remains `MISTAKE`. Mate outcomes bypass centipawn thresholds. The reported ply-20 label can therefore differ from plies 19, 21, 30 and 40 even at a larger raw loss. Important-moment selection has no spacing or maximum cap; `MISTAKE` losses ≥1.0 are included, so ply 29 is eligible.
- **Affected files:** `src/test/java/com/dakshcontent/chess/agent/service/MoveEvaluationServiceTests.java` and this log.
- **Tests written:** Added symmetric White/Black tests using evaluation contexts matching the supplied loss/classification examples, plus a moment-selection regression verifying ply 29 (`MISTAKE`, loss 2.46) is included between adjacent blunders in chronological order.
- **Tests executed:** Targeted `MoveEvaluationServiceTests`, `ChessAnalysisServiceTests`, and `StockfishServiceTests` passed. Full `mvn test` passed: 33 tests, 0 failures, 0 errors. `git diff --check` passed.
- **Impact/limitations:** No classification or selection behavior changed because the code’s described rules explain the outputs when the omitted position evaluations are considered. The PGN and full before/after scores for the latest game are unavailable, so exact game classification and real-game calibration remain unverified.

## 2026-12-03 — Contextual move classification and moment ordering

- **Change type:** Classification policy correction, configuration, and deterministic important-moment selection.
- **Root causes:** Loss thresholds and contextual position limits were hard-coded, so policy could not be tuned or clearly described in deployment configuration. The “throws away a win” check required the mover to fall to at least 1.5 pawns behind; a move that discarded a winning advantage but left the player near equality could be mislabeled `MISTAKE`. Moment deduplication used the legacy `moveNumber` field and chronological order depended on input order.
- **Changes:** Kept evaluation perspective and the 0.30/1.0/2.0 loss bands. A loss at/above the blunder band now becomes `BLUNDER` if the mover starts at/above the configured winning threshold and finishes at/below the retained-advantage boundary (default +0.5 pawns), or if a player not already clearly lost falls to at/below the already-lost boundary (default -2.0). Larger losses that preserve a clear advantage, or further worsen an already-lost position, remain `MISTAKE`. All classification and moment-loss thresholds are constructor-injected from `chess.classification.*` properties with validated finite defaults. Important moments now deduplicate by ply and played move and are explicitly sorted chronologically; the existing inclusion policy for blunders, mate events, mistakes, inaccuracies and turning points is retained.
- **Affected files:** `MoveEvaluationService.java`, `application.properties`, `MoveEvaluationServiceTests.java`, and this log.
- **Tests written:** Added both-color evaluations for reported plies 19, 20, 21, 27, 28, 30 and 40 using their position contexts; config threshold, invalid-policy, and non-finite value tests; and important-moment coverage for ply 29, adjacent severe moves, unsorted input, deduplication, and chronological output.
- **Tests executed:** Focused `MoveEvaluationServiceTests`, `ChessAnalysisServiceTests`, and `StockfishServiceTests` passed (31 tests). Full `mvn test` passed (36 tests, 0 failures, 0 errors, 0 skipped). `git diff --check` passed.
- **Impact/limitations:** Existing response structure and mate-score handling are unchanged. The configured defaults are explainable policy boundaries but have not been statistically calibrated against a labeled game corpus. Original PGN and the latest complete before/after evaluations were unavailable, so sample-case tests exercise representative contexts, not a replay of the actual game.

## 2026-12-03 — Matched root-move evaluation

- **Change type:** Evaluation-pipeline feature, classification correction, response extension, and regression testing.
- **Root cause:** Move quality was classified from the difference between two independent position evaluations: the pre-move root and the position after the played move. This is useful for the evaluation graph but is not a direct best-move-versus-played-move comparison, so its score delta can differ from the actual candidate move loss used for human-facing labels.
- **Changes:** Reused the existing Stockfish process for sequential unrestricted and UCI `searchmoves` searches at the existing configured depth. Restricted searches use only legal PGN moves, share the exact root FEN and engine configuration, deduplicate identical root-FEN/move requests, ignore bounded or missing exact scores, cancel timed-out searches with `stop` and drain `bestmove`, and log attempted search count and elapsed time. Matched centipawn loss is calculated from both root scores in mover perspective; differences within 0.10 pawns are treated as search noise, while larger negative losses remain negative. Mate scores stay distinct and use mate-specific classification. The current loss bands and contextual thresholds were retained; context now uses the matched candidate scores. If a matched score is unavailable, the response exposes status/diagnostic and classification is `UNAVAILABLE` rather than `GOOD`.
- **Position graph and API compatibility:** Preserved the meanings of `evaluationBefore`, `evaluationAfter`, and legacy `evaluationLoss`. Added `bestMoveScore`, `bestMoveMate`, `playedMoveScore`, `playedMoveMate`, `matchedMoveLoss`, `matchedEvaluationStatus`, and `matchedEvaluationDiagnostic`; values are additive and score values are White-positive, while mate distances are separate. Added `MISSED_MATE` for a missed winning mate and `UNAVAILABLE` for moves whose matched quality cannot be determined. Updated the README with field meanings, tolerance, status values, classification behavior, and search cost.
- **Important moments:** Selection uses matched loss when the matched result is available, preserves the existing effective thresholds and chronological deduplication, and includes the new missed-mate event. The ply-29 regression now verifies selection using a matched loss of 2.46; no spacing cap or arbitrary maximum was added.
- **Files modified:** `StockfishService.java`, `ChessAnalysisService.java`, `MoveEvaluationService.java`, `MoveAnalysis.java`, `application.properties`, `README.md`, `StockfishServiceTests.java`, `ChessAnalysisServiceTests.java`, `MoveEvaluationServiceTests.java`, and this log.
- **Tests written:** Added fake-UCI-process tests for unrestricted/restricted command order, same-process sequencing, legal-move validation, duplicate request reuse, bounded scores, timeout cancellation, and engine failure. Added tests for White/Black matched-loss perspective, tolerance and negative loss, mate comparisons, contextual classifications, unavailable matched scores, preserved graph fields, matched-score response fields, configurable important-moment thresholds, mate moments, and ply-29 inclusion. Historical score fixtures continue testing the old before/after values and contextual policy; they do not assert unobserved matched engine scores.
- **Tests executed:** Focused `MoveEvaluationServiceTests`, `ChessAnalysisServiceTests`, and `StockfishServiceTests` passed (43 tests). Full `mvn test` passed (48 tests, 0 failures, 0 errors, 0 skipped). `git diff --check` passed.
- **Performance and limitations:** Each distinct played root/move pair adds at most one depth-limited search, approximately one extra search per played ply. The application logs count and elapsed time, but no real Stockfish executable or original PGN was available, so real-engine throughput impact and the new labels for the five historic positions could not be measured or replayed. POSIX fake-engine tests verify protocol behavior; they are not a substitute for an installed-Stockfish integration run.

## 2026-12-03 — Matched-score tolerance and classification safety

- **Change type:** Matched evaluation correctness, classification safety, moment-selection fix, and regression testing.
- **Problems found:** The matched-loss calculation replaced signed raw differences within ±0.10 pawns with zero, removing diagnostic information and making the tolerance implicit and non-configurable. A negative matched loss then flowed into the ordinary `< 0.30` threshold and could be labeled `GOOD`, despite representing search disagreement rather than proof of a better move. Important-moment selection also fell back to the legacy graph `evaluationLoss` whenever matched scores were unavailable, mixing two different metrics.
- **Changes:** Matched loss now retains the exact signed centipawn difference. A negative loss is classified `INCONCLUSIVE`; a small nonnegative loss up to the tolerance is neutral (`GOOD`); larger nonnegative losses continue through the existing 0.30/1.0/2.0 bands and contextual blunder rule. The 0.10-pawn tolerance is now configurable as `chess.classification.matched-score-tolerance`, defaults to the existing value, and must be finite, nonnegative, and below the inaccuracy threshold. Classification explicitly honors `UNAVAILABLE` status even if score fields are erroneously populated. Important-moment selection uses matched loss only when matched scores are available and no longer substitutes the graph loss; classified significant mistakes without matched data remain included conservatively. Restricted UCI commands now use the conventional `go searchmoves <move> depth <depth>` ordering.
- **Files modified:** `MoveEvaluationService.java`, `ChessAnalysisService.java`, `StockfishService.java`, `application.properties`, `README.md`, `MoveEvaluationServiceTests.java`, `StockfishServiceTests.java`, and this log.
- **Tests written:** Added raw-loss and classification boundary coverage below/at/above 0.10, negative losses, configurable tolerance, Black-to-move score conversion, unavailable-status enforcement, graph-loss non-fallback in moment selection, and the supplied ply-29 `f3d2` fixture (`matchedMoveLoss=2.86`, `MISTAKE`). Existing fake-UCI tests cover restricted search command, legal move validation, bounded scores, timeout, and engine failure.
- **Tests executed:** Focused `MoveEvaluationServiceTests`, `ChessAnalysisServiceTests`, and `StockfishServiceTests` passed (47 tests). Full `mvn test` passed (52 tests, 0 failures, 0 errors, 0 skipped). `git diff --check` passed.
- **Impact/limitations:** Existing response graph fields and classification loss bands are unchanged. `matchedMoveLoss` now reports the raw signed difference; negative values produce `INCONCLUSIVE`, rather than `GOOD`. No original PGN or installed Stockfish binary was available, so actual engine scores/classifications for the supplied ply-29 position and real-engine performance remain unverified. The tests use deterministic position/score fixtures and a POSIX fake UCI process.

## 2026-12-03 — Reuse unrestricted score for the best played move

- **Date:** 2026-12-03
- **Type:** Performance improvement
- **Files Changed:** `StockfishService.java`, `PROJECT_CHANGES.md`
- **Description:** When a validated `PlayedMoveRequest.playedMove` exactly matches the unrestricted analysis's `bestMove`, the service reuses the root evaluation for both matched scores and assigns the same `AVAILABLE` or `MATE_COMPARISON` status used by a completed restricted search. No restricted search is issued for that request. Requests for other legal moves retain the existing restricted-search path. Added logging for skipped and executed restricted searches.
- **Reason:** Searching the best move again from the same root and with the same configured search returns a redundant candidate score; reuse avoids that engine work while preserving matched-move fields and downstream classification behavior.
- **Testing:** No test files were changed, as requested. `StockfishServiceTests`: 11 run, 7 passed, 4 failed. The four failures are assertions that expect a restricted search even though their played move (`e2e4`) is the unrestricted `bestMove`; the optimization now correctly reuses the root score, so those fixtures need updating in a later test change. Full `mvn test`: 52 run, 48 passed, 4 failed (the same four assertions). The remaining existing test classes passed: 41 tests. No real Stockfish binary was used.
- **Impact:** No API, classification threshold, depth, timeout, interruption, process-cleanup, or search-concurrency behavior is intentionally changed. Matched analysis remains in place for non-best played moves. The existing restricted-search tests currently encode the pre-optimization behavior for best-move requests and fail for that expected reason.

## 2026-12-03 — Align restricted-search test fixtures with best-move reuse

- **Date:** 2026-12-03
- **Type:** Testing
- **Files Changed:** `StockfishServiceTests.java`, `PROJECT_CHANGES.md`
- **Description:** Updated restricted-search fake-engine tests to play `d2d4` while the unrestricted engine returns `e2e4`, preserving coverage of restricted score parsing, bounds, engine failure, and timeout. Added a regression test asserting that a played best move reuses the unrestricted evaluation and issues no `searchmoves` command. Increased the timeout fixture's engine timeout and delayed response to avoid initialization timeouts being confused with the intended restricted-search timeout.
- **Reason:** The previous fake-engine fixtures used the engine's best move as the played move; after the optimization, they exercised score reuse rather than their intended restricted-search behaviors.
- **Testing:** `StockfishServiceTests`: 12 tests passed. Full `mvn test`: 53 tests passed, 0 failures, 0 errors, 0 skipped. `git diff --check` passed.
- **Impact:** Tests now reflect the optimized behavior and continue to validate the unchanged restricted-search path for non-best moves. No production code, API, or classification behavior changed in this follow-up.

## 2026-12-03 — Bound complete chess-analysis requests

- **Date:** 2026-12-03
- **Type:** Reliability and timeout handling
- **Files Changed:** `StockfishService.java`, `ChessAnalysisService.java`, `AnalysisTimeoutException.java`, `ApiExceptionHandler.java`, `application.properties`, `README.md`, `StockfishServiceTests.java`, `ChessAnalysisServiceTests.java`, and this log.
- **Description:** Added `chess.analysis.timeout-ms` (default 600,000 ms), started once at the beginning of `ChessAnalysisService.analyze()`. Its absolute deadline is passed to Stockfish and caps initialization and every unrestricted or matched restricted search at the lesser of the overall remaining time and existing `stockfish.timeout-ms`. Deadline checks run before each new search and before returning completed results. Expiry raises `AnalysisTimeoutException`, discards the in-progress analysis, and maps to HTTP 504. Added search start/completion/timeout/failure logs with search type and position identifier, without logging FENs. Adjusted cleanup so the process is stopped before closing its output reader; this prevents reader-close from waiting on the output-reader thread while that thread is blocked reading a live process pipe.
- **Reason:** Individual searches had independent timeouts, so a long game could extend the API request across many sequential searches. In addition, the old try-with-resources order closed `BufferedReader` before `finally` stopped Stockfish. Because the background reader can hold the reader lock while blocked in `readLine()`, closing it could block before process cleanup, preventing timeout exceptions from returning.
- **Testing:** Added fake-engine tests for overall timeout during unrestricted and matched searches, process termination after expiry, distinction from the existing per-search timeout, and successful matched evaluation within the available deadline. Updated ChessAnalysisService test doubles for the shared absolute-deadline call. Targeted `StockfishServiceTests` and `ChessAnalysisServiceTests`: 21 passed. Full `mvn test`: 56 passed, 0 failures, 0 errors, 0 skipped. `git diff --check` passed. Fake UCI executables were used; no real Stockfish binary was run.
- **Impact:** Matched-move evaluation, score/mate handling, classification thresholds, important-moment selection, search depth, and best-move search-skipping behavior remain unchanged. Overall timeout returns an explicit HTTP 504 instead of partial success. Process termination and reader cleanup may take up to the existing one-second graceful-stop interval before forcible termination.

## 2026-12-04 — Correct matched-search UCI command order

- **Date:** 2026-12-04
- **Type:** Bug fix and testing
- **Files Changed:** `StockfishService.java`, `StockfishServiceTests.java`, and this log.
- **Description:** Matched searches now send `go depth <depth> searchmoves <move>`, leaving `searchmoves` and its move list at the end of the UCI command. Updated fake-engine fixtures and assertions to verify the exact command order. Unrestricted searches still send `go depth <depth>`.
- **Reason:** Stockfish parses `searchmoves` as the final command parameter; placing `depth` after the move can cause restricted searches to be parsed incorrectly.
- **Testing:** `StockfishServiceTests`: 15 passed, 0 failures, 0 errors, 0 skipped. Full `mvn test`: 56 passed, 0 failures, 0 errors, 0 skipped. `git diff --check` passed.
- **Impact:** Matched evaluation, evaluation semantics, depth, timeouts, classification thresholds, and important-moment selection are unchanged; only the matched UCI command parameter order changed.

## 2026-12-05 — Add compact chess analysis endpoint

- **Date:** 2026-12-05
- **Type:** API feature and testing
- **Files Changed:** `ChessController.java`, `CompactChessAnalysisResponse.java`, `ChessControllerTests.java`, `README.md`, and this log.
- **Description:** Added `POST /api/chess/analyze/compact` for both existing request media types. The endpoint projects one existing `ChessAnalysisService.analyze()` result into a compact DTO with game metadata, total plies, counts of every move classification, important-moment ply references, and move identification/classification/matched-loss fields. Nullable mate fields are omitted when absent. The detailed endpoint and DTO are unchanged.
- **Reason:** Provide a commentary-oriented response without the internal FEN/evaluation payload, while preserving the existing detailed API for current consumers.
- **Testing:** Added controller tests for detailed response compatibility, compact text and JSON requests, single service invocation, classification counts including unavailable/inconclusive/mate classifications, important-moment references, omitted verbose/ordinary-mate fields, included mate fields, and missing matched-evaluation values. Targeted `ChessControllerTests` and `ChessAnalysisServiceTests`: 10 passed. Full `mvn test`: 60 passed, 0 failures, 0 errors, 0 skipped.
- **Impact:** Existing `/api/chess/analyze` response fields, calculations, and classifications remain unchanged. The compact API is additive. Investigation of the reported ply 27 found no original matched-score output or log in the repository; therefore its specific contextual classification branch cannot be proven from the reported loss and label alone, and no classification rules were changed.

## 2026-12-05 — Serve compact response from the existing analysis route

- **Date:** 2026-12-05
- **Type:** API behavior adjustment
- **Files Changed:** `ChessController.java`, `ChessControllerTests.java`, `README.md`, and this log.
- **Description:** The existing `POST /api/chess/analyze` route now returns the compact response by default for both supported request formats. `?format=detailed` returns the original detailed DTO. Both formats invoke the analysis service exactly once; the separate `/analyze/compact` route was removed.
- **Reason:** Use one existing route for compact output while retaining an explicit option for consumers who need the detailed response.
- **Testing:** Updated controller tests verify compact-by-default for text and JSON, detailed response structure using `format=detailed`, and one analysis invocation per request. Targeted `ChessControllerTests`: 4 passed, 0 failures, 0 errors, 0 skipped. Full `mvn test`: 60 passed, 0 failures, 0 errors, 0 skipped.
- **Impact:** The default JSON response at the existing route changes to compact, so clients depending on detailed fields must request `?format=detailed`. Analysis calculations and classification behavior are unchanged.

## 2026-12-05 — Remove flaky timeout-test log-file dependency

- **Date:** 2026-12-05
- **Type:** Test reliability
- **Files Changed:** `StockfishServiceTests.java` and this log.
- **Description:** Removed the per-search-versus-overall-timeout test's assertion that an asynchronously written fake-engine log file exists. The test continues to assert that the exception is caused by `StockfishTimeoutException` and is not an overall analysis timeout.
- **Reason:** The complete suite intermittently failed with `NoSuchFileException` for that log despite the timeout behavior itself being correct; the file-existence assertion was not needed to verify the intended distinction.
- **Testing:** Targeted `StockfishServiceTests` and `ChessControllerTests`: 19 passed, 0 failures, 0 errors, 0 skipped. Full `mvn test`: 60 passed, 0 failures, 0 errors, 0 skipped. `git diff --check` passed.
- **Impact:** Production behavior is unchanged; the timeout test now asserts its contract without depending on process-output logging timing.

## 2026-12-05 — Refine compact analysis response on the existing route

- **Date:** 2026-12-05
- **Type:** API response adjustment and testing
- **Files Changed:** `ChessController.java`, `CompactChessAnalysisResponse.java`, `ChessControllerTests.java`, `README.md`, and this log.
- **Description:** Kept a single `POST /api/chess/analyze` route, with compact output by default and the original detailed response selected by `?detail=true`. The compact response now returns all played moves as an ordered array of UCI strings and includes detailed fields only for important moments (`ply`, `move`, `bestMove`, `classification`, matched loss as `loss`, and non-null mate values). Classification counts continue to count every move.
- **Reason:** Match the compact API shape to the commentary consumer while avoiding duplicate move objects for every ply, without changing internal analysis or classifications.
- **Testing:** Updated controller tests for compact text/JSON requests, detailed text/JSON requests, move order, important moment references and mate fields, all classification counts, and single analysis invocation. Targeted `ChessControllerTests`: 4 passed, 0 failures, 0 errors, 0 skipped. Full `mvn test`: 60 passed, 0 failures, 0 errors, 0 skipped. `git diff --check` passed.
- **Impact:** The default remains compact. Existing clients requiring the detailed response must use `?detail=true`. The prior `format` parameter is no longer the detailed-mode selector.

## 2026-12-05 — Shape compact response for commentary input

- **Date:** 2026-12-05
- **Type:** API response feature and testing
- **Files Changed:** `ChessController.java`, `CompactChessAnalysisResponse.java`, `ChessControllerTests.java`, `README.md`, and this log.
- **Description:** Nested compact game metadata under `game`, including Elo and termination headers when available. Kept the complete ordered UCI move list and existing classification counts; important moments remain those already selected and include only compact move, loss, and applicable mate information. Missing optional metadata and matched losses are omitted. Added validation that each important moment's ply and move match the full move list.
- **Reason:** Reduce commentary-agent payload size while retaining game context, all played moves, selected moments, and mate details.
- **Testing:** Added focused tests for metadata presence/omission, compact payload shape, move order, important moment references, classification-count total, mate data, missing matched loss, detailed response structure, both request formats, and single analysis execution. Targeted `ChessControllerTests`: 6 passed, 0 failures, 0 errors, 0 skipped. Full `mvn test`: 62 passed, 0 failures, 0 errors, 0 skipped. `git diff --check` passed.
- **Impact:** Compact response is still the default at the existing endpoint. The original detailed response remains available unchanged with `?detail=true`. Stockfish analysis and classification behavior are unchanged.

## 2026-12-05 — Minimize commentary analysis payload

- **Date:** 2026-12-05
- **Type:** API response adjustment and testing
- **Files Changed:** `ChessController.java`, `CompactChessAnalysisResponse.java`, `ChessControllerTests.java`, `README.md`, and this log.
- **Description:** Reduced the default response to the submitted PGN and the already-selected important moments. Each moment contains ply, played move, classification, available best move and matched loss, and applicable mate values; unavailable optional values are omitted.
- **Reason:** Minimize commentary-agent input while preserving original game context and the selected analysis details needed to explain key moments.
- **Testing:** Added/updated focused tests for exact top-level fields, original PGN preservation, moment move/classification mapping, omitted unavailable values, mate fields, the unchanged detailed mode, and both request formats. Targeted `ChessControllerTests`: 5 passed, 0 failures, 0 errors, 0 skipped. Full `mvn test`: 61 passed, 0 failures, 0 errors, 0 skipped. `git diff --check` passed.
- **Impact:** Default compact JSON is smaller and has a new shape; clients needing the detailed response continue to use `?detail=true`. Stockfish, matched-loss calculations, classifications, and important-moment selection are unchanged.

## 2026-12-05 — Omit reconstructable move data from commentary response

- **Date:** 2026-12-05
- **Type:** API response adjustment and testing
- **Files Changed:** `CompactChessAnalysisResponse.java`, `ChessControllerTests.java`, `README.md`, and this log.
- **Description:** Removed `playedMove` from compact important moments. The optional best move is omitted if absent, empty, `(none)`, or identical to the played move; unavailable loss and mate fields remain omitted.
- **Reason:** The played move can be reconstructed from the unchanged submitted PGN and ply, further reducing commentary payload size.
- **Testing:** Added assertions for original PGN and ply preservation, omitted played moves, omission of a same-as-played best move, retention of a distinct best move and mate fields, and unchanged detailed response behavior. Targeted and full test results: pending.
- **Impact:** Compact response moments no longer include played moves. The detailed `?detail=true` response and all analysis behavior are unchanged.

## 2026-12-05 — Remove PGN from compact response

- **Date:** 2026-12-05
- **Type:** API response adjustment and testing
- **Files Changed:** `CompactChessAnalysisResponse.java`, `ChessController.java`, `ChessControllerTests.java`, `README.md`, and this log.
- **Description:** Removed the submitted PGN from the default compact response; it now contains only `importantMoments`.
- **Reason:** The user confirmed the PGN should not be sent in the compact output.
- **Testing:** Updated compact text and JSON request tests to assert the PGN is absent and important moments remain. Targeted `ChessControllerTests`: 5 passed, 0 failures, 0 errors, 0 skipped. Full `mvn test`: 61 passed, 0 failures, 0 errors, 0 skipped. `git diff --check` passed.
- **Impact:** Compact response is now only `{"importantMoments":[...]}`. `?detail=true` remains unchanged.

## 2026-12-05 — Restore PGN to compact response

- **Date:** 2026-12-05
- **Type:** API response correction and testing
- **Files Changed:** `CompactChessAnalysisResponse.java`, `ChessController.java`, `ChessControllerTests.java`, `README.md`, and this log.
- **Description:** Restored the original submitted PGN as a top-level field in the default compact response; important-moment payload fields remain unchanged.
- **Reason:** The user clarified that PGN must remain in the compact response.
- **Testing:** Updated compact text and JSON request tests to verify the exact submitted PGN is returned. Targeted `ChessControllerTests`: 5 passed, 0 failures, 0 errors, 0 skipped. Full `mvn test`: 61 passed, 0 failures, 0 errors, 0 skipped. `git diff --check` passed.
- **Impact:** Compact response is `{"pgn":"...","importantMoments":[...]}`. Detailed mode remains unchanged.

## 2026-12-06 — Replace Gemini manual integration with official SDK

- **Date:** 2026-12-06
- **Type:** Feature / dependency integration
- **Files Changed:** `pom.xml`, `application.properties`, `README.md`, `ApiExceptionHandler.java`, commentary controller/DTO/service/client/prompt classes, and this log.
- **Description:** Added the official `com.google.genai:google-genai:1.57.0` dependency and replaced Gemini manual HTTP communication with the SDK. Added compact-analysis commentary DTOs, prompt building, structured JSON output configuration, ply validation, and the `/api/chess/commentary` endpoint.
- **Reason:** Use Google's supported Java SDK for Gemini communication while preserving the existing chess-analysis pipeline.
- **Testing:** No test cases added or modified, as requested. Maven compilation succeeded with `mvn -DskipTests compile`; test suite was not run.
- **Impact:** Gemini now requires `GEMINI_API_KEY` at request time and a configurable model. Existing Stockfish and detailed `/api/chess/analyze` behavior remain unchanged.

## 2026-12-10 — Generate commentary in the analysis response

- **Date:** 2026-12-10
- **Type:** Feature
- **Files Changed:** `ChessController.java`, `ChessAnalysisWithCommentaryResponse.java`, `CommentaryPromptBuilder.java`, `README.md`, and this log.
- **Description:** The default `POST /api/chess/analyze` workflow now builds its existing compact analysis once and passes that object directly to the existing `CommentaryService`. The response combines the compact analysis with Gemini commentary and a commentary status. Commentary failures preserve the completed analysis and return a safe error message. The prompt now targets YouTube Shorts narration with one sentence of at most 12 words per important moment, supplied ply preservation, and constraints against invented details and spoken UCI notation. The `detail=true` behavior and standalone `/api/chess/commentary` endpoint are unchanged.
- **Reason:** Let clients submit PGN once to receive both existing Stockfish analysis and generated commentary, without repeating engine analysis or duplicating Gemini integration.
- **Testing:** No tests were added or modified, as requested. `mvn -DskipTests compile` succeeded. Tests were not run.
- **Impact:** Default compact analysis responses are now wrapped as `analysis` and include `commentaryStatus`, `commentary`, and (on failure) `commentaryError`. Detailed responses and Stockfish analysis fields/classifications remain unchanged.

## 2026-12-10 — Preserve ChessController constructor compatibility

- **Date:** 2026-12-10
- **Type:** Bug Fix
- **Files Changed:** `ChessController.java` and this log.
- **Description:** Retained the original one-argument `ChessController(ChessAnalysisService)` constructor for existing direct instantiations and explicitly marked the two-argument constructor for Spring dependency injection. If the compatibility constructor is used for compact analysis without commentary wiring, the response reports commentary failure while preserving analysis.
- **Reason:** Existing controller callers and tests still compile against the prior constructor signature.
- **Testing:** `mvn -DskipTests compile` succeeded after this adjustment. Tests were not run.
- **Impact:** Spring-managed requests continue to invoke the configured `CommentaryService`; existing one-argument construction remains source-compatible.

## 2026-12-10 — Allow startup without Gemini credentials

- **Date:** 2026-12-10
- **Type:** Configuration bug fix
- **Files Changed:** `application.properties` and this log.
- **Description:** Made the `GEMINI_API_KEY` placeholder optional so the application can start without Gemini credentials; Gemini requests still report commentary generation failure safely when no key is configured.
- **Reason:** Application context startup failed when the environment variable was absent, preventing the API from serving chess analysis independently.
- **Testing:** Not run, per the task constraint to run only `mvn -DskipTests compile`.
- **Impact:** Application startup no longer requires `GEMINI_API_KEY`; successful Gemini commentary still requires the key.

## 2026-12-10 — Update compact response assertions for commentary

- **Date:** 2026-12-10
- **Type:** Testing
- **Files Changed:** `ChessControllerTests.java` and this log.
- **Description:** Updated existing compact text, JSON, and empty-moments assertions to validate the combined `analysis` and commentary response. Controller tests now inject a mocked `CommentaryService` and verify successful commentary fields.
- **Reason:** The previous assertions expected the old two-field compact response and failed after the intended response contract added commentary status and content.
- **Testing:** Not run per the task's compile-only validation instruction. `mvn -DskipTests compile` will be run after these edits.
- **Impact:** No production behavior changed.
