package com.dakshcontent.chess.agent.service;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.github.bhlangonijr.chesslib.Board;

@Service
public class StockfishService {

	private static final Logger LOGGER = LoggerFactory.getLogger(StockfishService.class);

	private final String stockfishPath;
	private final int depth;
	private final long timeoutMs;
	private final long analysisTimeoutMs;

	public StockfishService(@Value("${stockfish.path}") String stockfishPath,
			@Value("${stockfish.depth}") int depth, @Value("${stockfish.timeout-ms:120000}") long timeoutMs) {
		this(stockfishPath, depth, timeoutMs, 600_000);
	}

	@Autowired
	public StockfishService(@Value("${stockfish.path}") String stockfishPath,
			@Value("${stockfish.depth}") int depth, @Value("${stockfish.timeout-ms:120000}") long timeoutMs,
			@Value("${chess.analysis.timeout-ms:600000}") long analysisTimeoutMs) {
		if (stockfishPath == null || stockfishPath.isBlank()) {
			throw new IllegalArgumentException("Stockfish path must not be empty");
		}
		if (depth <= 0) {
			throw new IllegalArgumentException("Stockfish depth must be positive");
		}
		if (timeoutMs <= 0) {
			throw new IllegalArgumentException("Stockfish timeout must be positive");
		}
		if (analysisTimeoutMs <= 0) {
			throw new IllegalArgumentException("Overall analysis timeout must be positive");
		}
		this.stockfishPath = stockfishPath;
		this.depth = depth;
		this.timeoutMs = timeoutMs;
		this.analysisTimeoutMs = analysisTimeoutMs;
	}

	public List<PositionAnalysis> analyzePositions(List<String> positions) {
		return analyzePositionsWithPlayedMoves(positions, List.of()).positionAnalyses();
	}

	public AnalysisBatch analyzePositionsWithPlayedMoves(
			List<String> positions, List<PlayedMoveRequest> playedMoveRequests) {
		long analysisStartedAt = System.nanoTime();
		return analyzePositionsWithPlayedMoves(positions, playedMoveRequests, analysisStartedAt,
				analysisDeadlineAfter(analysisStartedAt));
	}

	long analysisDeadlineAfter(long analysisStartedAt) {
		return deadlineAfter(analysisStartedAt, analysisTimeoutMs);
	}

	void ensureAnalysisTimeRemaining(long analysisDeadline, long analysisStartedAt, String operation) {
		if (remainingNanos(analysisDeadline) <= 0) {
			throw analysisTimeout(analysisStartedAt, operation);
		}
	}

	AnalysisBatch analyzePositionsWithPlayedMoves(List<String> positions,
			List<PlayedMoveRequest> playedMoveRequests, long analysisStartedAt, long analysisDeadline) {
		if (positions.isEmpty()) {
			if (playedMoveRequests.isEmpty()) {
				return new AnalysisBatch(List.of(), Map.of());
			}
			throw new IllegalArgumentException("Played-move searches require analyzed root positions");
		}

		List<PositionState> positionStates = new ArrayList<>(positions.size());
		Map<String, PositionState> positionStateByFen = new LinkedHashMap<>();
		boolean allPositionsTerminal = true;
		for (String fen : positions) {
			ensureAnalysisTimeRemaining(analysisDeadline, analysisStartedAt, "checking game positions");
			PositionState positionState = getPositionState(fen);
			positionStates.add(positionState);
			positionStateByFen.put(fen, positionState);
			allPositionsTerminal &= positionState.terminalAnalysis() != null;
		}

		Set<PlayedMoveRequest> uniqueRequests = new LinkedHashSet<>(playedMoveRequests);
		validatePlayedMoveRequests(uniqueRequests, positionStateByFen, analysisDeadline, analysisStartedAt);
		if (allPositionsTerminal && uniqueRequests.isEmpty()) {
			ensureAnalysisTimeRemaining(analysisDeadline, analysisStartedAt, "completing position analysis");
			return new AnalysisBatch(positionStates.stream().map(PositionState::terminalAnalysis).toList(), Map.of());
		}

		Process process = null;
		List<PositionAnalysis> results = new ArrayList<>(positions.size());
		Map<String, PositionAnalysis> analysesByFen = new LinkedHashMap<>();
		Map<PlayedMoveRequest, MatchedMoveAnalysis> matchedAnalyses = new LinkedHashMap<>();
		Map<String, Integer> positionNumberByFen = new LinkedHashMap<>();
		for (int index = 0; index < positions.size(); index++) {
			positionNumberByFen.putIfAbsent(positions.get(index), index + 1);
		}
		BufferedReader engineReader = null;

		try {
			if (!allPositionsTerminal || !uniqueRequests.isEmpty()) {
				ensureAnalysisTimeRemaining(analysisDeadline, analysisStartedAt, "starting Stockfish");
				process = startStockfish();
				engineReader = new BufferedReader(
						new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
				try (BufferedWriter writer = new BufferedWriter(
						new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8))) {
					BlockingQueue<OutputLine> output = new LinkedBlockingQueue<>();
					startOutputReader(engineReader, output);
					initialize(writer, output, analysisDeadline, analysisStartedAt);

					for (int i = 0; i < positions.size(); i++) {
						ensureAnalysisTimeRemaining(analysisDeadline, analysisStartedAt,
								"before unrestricted search for position " + (i + 1));
						PositionState positionState = positionStates.get(i);
						PositionAnalysis analysis = positionState.terminalAnalysis() == null
								? analyzePosition(writer, output, positions.get(i), i + 1,
										analysisDeadline, analysisStartedAt)
								: positionState.terminalAnalysis();
						PositionAnalysis withStatus = new PositionAnalysis(analysis.bestMove(),
								analysis.evaluation().withPositionStatus(positionState.status()));
						results.add(withStatus);
						analysesByFen.put(positions.get(i), withStatus);
					}

					boolean engineFailed = false;
					String engineFailure = null;
					long matchedSearchStartedAt = System.nanoTime();
					int matchedSearchCount = 0;
					int matchedSearchSkippedCount = 0;
					for (PlayedMoveRequest request : uniqueRequests) {
						int positionNumber = positionNumberByFen.getOrDefault(request.fen(), 0);
						ensureAnalysisTimeRemaining(analysisDeadline, analysisStartedAt,
								"before matched search for position " + positionNumber);
						PositionAnalysis rootAnalysis = analysesByFen.get(request.fen());
						if (rootAnalysis == null || rootAnalysis.evaluation().isCheckmate()
								|| rootAnalysis.evaluation().isStalemate()) {
							matchedSearchSkippedCount++;
							matchedAnalyses.put(request, MatchedMoveAnalysis.unavailable(
									rootAnalysis == null ? null : rootAnalysis.evaluation(),
									"Root position has no searchable move."));
							continue;
						}
						if (request.playedMove().equals(rootAnalysis.bestMove())) {
							MatchedStatus status = rootAnalysis.evaluation().isMate()
									? MatchedStatus.MATE_COMPARISON
									: MatchedStatus.AVAILABLE;
							matchedAnalyses.put(request, new MatchedMoveAnalysis(rootAnalysis.evaluation(),
									rootAnalysis.evaluation(), status, null));
							matchedSearchSkippedCount++;
							continue;
						}
						if (engineFailed) {
							matchedSearchSkippedCount++;
							matchedAnalyses.put(request, MatchedMoveAnalysis.unavailable(
									rootAnalysis.evaluation(),
									"Skipped after a prior restricted-search failure: " + engineFailure));
							continue;
						}
						try {
							matchedSearchCount++;
							SearchResult playedSearch = searchPosition(writer, output,
									request.fen(), request.playedMove(), "matched",
									"position " + positionNumber + " move " + request.playedMove(),
									analysisDeadline, analysisStartedAt);
							String diagnostic = playedSearch.diagnostic();
							if (diagnostic == null && !request.playedMove().equals(playedSearch.bestMove())) {
								diagnostic = "Restricted search did not return the requested move.";
							}
							if (diagnostic == null && playedSearch.evaluation() != null) {
								MatchedStatus status = rootAnalysis.evaluation().isMate()
										|| playedSearch.evaluation().isMate()
												? MatchedStatus.MATE_COMPARISON
												: MatchedStatus.AVAILABLE;
								matchedAnalyses.put(request, new MatchedMoveAnalysis(rootAnalysis.evaluation(),
										playedSearch.evaluation(), status, null));
							} else {
								matchedAnalyses.put(request, MatchedMoveAnalysis.unavailable(
										rootAnalysis.evaluation(), diagnostic == null
												? "Restricted search returned no exact score."
												: diagnostic));
							}
						} catch (IOException e) {
							engineFailed = true;
							engineFailure = e.getMessage();
							matchedAnalyses.put(request, MatchedMoveAnalysis.unavailable(
									rootAnalysis.evaluation(), "Restricted search failed: " + engineFailure));
						}
					}
					if (!engineFailed) {
						sendCommand(writer, "quit");
					}
					if (matchedSearchCount > 0 || matchedSearchSkippedCount > 0) {
						long elapsedMillis = TimeUnit.NANOSECONDS.toMillis(
								System.nanoTime() - matchedSearchStartedAt);
						LOGGER.info("Stockfish processed matched root-move requests: {} searches skipped, "
								+ "{} restricted searches executed at depth {} in {} ms{}",
								matchedSearchSkippedCount, matchedSearchCount, depth, elapsedMillis,
								engineFailed ? " before an engine failure" : "");
					}
				}
			}

			for (PlayedMoveRequest request : uniqueRequests) {
				matchedAnalyses.putIfAbsent(request, MatchedMoveAnalysis.unavailable(
						null, "No matched search result was produced."));
			}
			ensureAnalysisTimeRemaining(analysisDeadline, analysisStartedAt, "completing Stockfish analysis");
			return new AnalysisBatch(List.copyOf(results), Map.copyOf(matchedAnalyses));
		} catch (IOException e) {
			throw new IllegalStateException("Failed to communicate with Stockfish", e);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("Interrupted while communicating with Stockfish", e);
		} finally {
			stopProcess(process);
			closeReader(engineReader);
		}
	}

	private void validatePlayedMoveRequests(Set<PlayedMoveRequest> requests,
			Map<String, PositionState> positionStateByFen, long analysisDeadline, long analysisStartedAt) {
		for (PlayedMoveRequest request : requests) {
			ensureAnalysisTimeRemaining(analysisDeadline, analysisStartedAt, "validating played moves");
			PositionState positionState = positionStateByFen.get(request.fen());
			if (positionState == null) {
				throw new IllegalArgumentException("Played-move request references an unanalyzed root FEN");
			}
			Board board = new Board();
			board.loadFromFen(request.fen());
			if (board.legalMoves().stream().noneMatch(move -> move.toString().equals(request.playedMove()))) {
				throw new IllegalArgumentException(
						"Played move " + request.playedMove() + " is illegal in its root position");
			}
		}
	}

	private Process startStockfish() throws IOException {
		return new ProcessBuilder(stockfishPath).redirectErrorStream(true).start();
	}

	private void startOutputReader(BufferedReader reader, BlockingQueue<OutputLine> output) {
		Thread thread = new Thread(() -> {
			try {
				String line;
				while ((line = reader.readLine()) != null) {
					output.offer(new OutputLine(line, null, false));
				}
				output.offer(new OutputLine(null, null, true));
			} catch (IOException e) {
				output.offer(new OutputLine(null, e, false));
			}
		}, "stockfish-output-reader");
		thread.setDaemon(true);
		thread.start();
	}

	private void initialize(BufferedWriter writer, BlockingQueue<OutputLine> output,
			long analysisDeadline, long analysisStartedAt)
			throws IOException, InterruptedException {
		ensureAnalysisTimeRemaining(analysisDeadline, analysisStartedAt, "initializing Stockfish");
		sendCommand(writer, "uci");
		waitFor(output, "uciok", analysisDeadline, analysisStartedAt, "waiting for uciok");

		ensureAnalysisTimeRemaining(analysisDeadline, analysisStartedAt, "initializing Stockfish readiness");
		sendCommand(writer, "isready");
		waitFor(output, "readyok", analysisDeadline, analysisStartedAt, "waiting for readyok");
	}

	private PositionAnalysis analyzePosition(BufferedWriter writer, BlockingQueue<OutputLine> output,
			String fen, int positionNumber, long analysisDeadline, long analysisStartedAt)
			throws IOException, InterruptedException {
		SearchResult result = searchPosition(writer, output, fen, null, "unrestricted",
				"position " + positionNumber, analysisDeadline, analysisStartedAt);
		if (result.evaluation() == null) {
			throw new IOException("Stockfish did not return an exact evaluation at depth " + depth);
		}
		return new PositionAnalysis(result.bestMove(), result.evaluation());
	}

	private SearchResult searchPosition(BufferedWriter writer, BlockingQueue<OutputLine> output,
			String fen, String searchMove, String searchType, String location,
			long analysisDeadline, long analysisStartedAt) throws IOException, InterruptedException {
		ensureAnalysisTimeRemaining(analysisDeadline, analysisStartedAt, "before " + searchType
				+ " search for " + location);
		long searchStartedAt = System.nanoTime();
		long searchDeadline = earlierDeadline(deadlineAfter(searchStartedAt, timeoutMs), analysisDeadline);
		LOGGER.info("Stockfish {} search started for {} at depth {}", searchType, location, depth);
		String bestMove = null;
		ChessEvaluation evaluation = null;
		int evaluationDepth = -1;

		try {
			sendCommand(writer, "position fen " + fen);
			sendCommand(writer, searchMove == null
					? "go depth " + depth
					: "go searchmoves " + searchMove + " depth " + depth);
			while (bestMove == null) {
				String line = readLine(output, searchDeadline, analysisDeadline,
						analysisStartedAt, searchType + " search for " + location);

				if (line.startsWith("info") && line.contains("score")) {
					SearchInfo searchInfo = extractSearchInfo(line);
					int reportedDepth = searchInfo.depth();
					if (reportedDepth >= depth && reportedDepth >= evaluationDepth) {
						ChessEvaluation reportedEvaluation = searchInfo.evaluation();
						if (reportedEvaluation != null) {
							evaluation = reportedEvaluation;
							evaluationDepth = reportedDepth;
						}
					}
				} else if (line.startsWith("bestmove")) {
					String[] parts = line.split("\\s+");
					if (parts.length < 2) {
						throw new IOException("Stockfish returned an invalid best move");
					}
					bestMove = parts[1];
				}
			}
		} catch (StockfishTimeoutException e) {
			if (remainingNanos(analysisDeadline) <= 0) {
				throw analysisTimeout(analysisStartedAt, searchType + " search for " + location);
			}
			LOGGER.warn("Stockfish {} search timed out for {} after {} ms (per-search limit)",
					searchType, location, elapsedMillis(searchStartedAt));
			if (searchMove == null) {
				throw e;
			}
			cancelSearchAndDrain(writer, output, analysisDeadline, analysisStartedAt, location);
			return new SearchResult(null, null,
					"Restricted search timed out at depth " + depth + " and was cancelled.");
		} catch (AnalysisTimeoutException e) {
			LOGGER.warn("Stockfish {} search reached the overall analysis deadline for {} after {} ms",
					searchType, location, elapsedMillis(searchStartedAt));
			throw e;
		} catch (IOException e) {
			LOGGER.warn("Stockfish {} search failed for {} after {} ms: {}",
					searchType, location, elapsedMillis(searchStartedAt), e.getMessage());
			throw e;
		} catch (InterruptedException e) {
			LOGGER.warn("Stockfish {} search interrupted for {} after {} ms",
					searchType, location, elapsedMillis(searchStartedAt));
			throw e;
		}

		LOGGER.info("Stockfish {} search completed for {} in {} ms",
				searchType, location, elapsedMillis(searchStartedAt));
		String diagnostic = evaluation == null
				? "Stockfish returned no exact score at depth " + depth + "."
				: null;
		return new SearchResult(bestMove, evaluation, diagnostic);
	}

	private void cancelSearchAndDrain(BufferedWriter writer, BlockingQueue<OutputLine> output,
			long analysisDeadline, long analysisStartedAt, String location)
			throws IOException, InterruptedException {
		sendCommand(writer, "stop");
		long cleanupDeadline = deadlineAfter(System.nanoTime(), Math.min(timeoutMs, 2_000));
		long deadline = earlierDeadline(cleanupDeadline, analysisDeadline);
		while (true) {
			if (readLine(output, deadline, analysisDeadline, analysisStartedAt,
					"cancelling matched search for " + location).startsWith("bestmove")) {
				return;
			}
		}
	}

	PositionState getPositionState(String fen) {
		Board board = new Board();
		board.loadFromFen(fen);
		if (board.legalMoves().isEmpty()) {
			boolean whiteToMove = isWhiteToMove(fen);
			if (board.isMated()) {
				return new PositionState(ChessEvaluation.PositionStatus.CHECKMATE,
						new PositionAnalysis("(none)", ChessEvaluation.checkmate(!whiteToMove)));
			}
			return new PositionState(ChessEvaluation.PositionStatus.STALEMATE,
					new PositionAnalysis("(none)", ChessEvaluation.stalemate()));
		}

		ChessEvaluation.PositionStatus status = board.isKingAttacked()
				? ChessEvaluation.PositionStatus.CHECK
				: ChessEvaluation.PositionStatus.ACTIVE;
		return new PositionState(status, null);
	}

	private boolean isWhiteToMove(String fen) {
		String[] fields = fen.split("\\s+");
		if (fields.length < 2 || (!"w".equals(fields[1]) && !"b".equals(fields[1]))) {
			throw new IllegalArgumentException("Invalid FEN side-to-move field");
		}
		return "w".equals(fields[1]);
	}

	private void sendCommand(BufferedWriter writer, String command) throws IOException {
		writer.write(command);
		writer.newLine();
		writer.flush();
	}

	private void waitFor(BlockingQueue<OutputLine> output, String expected,
			long analysisDeadline, long analysisStartedAt, String operation)
			throws IOException, InterruptedException {
		long operationDeadline = deadlineAfter(System.nanoTime(), timeoutMs);
		while (!expected.equals(readLine(output, operationDeadline, analysisDeadline,
				analysisStartedAt, operation))) {
			// Continue until Stockfish signals that it is ready.
		}
	}

	private String readLine(BlockingQueue<OutputLine> output, long operationDeadline,
			long analysisDeadline, long analysisStartedAt, String operation)
			throws IOException, InterruptedException {
		ensureAnalysisTimeRemaining(analysisDeadline, analysisStartedAt, operation);
		long now = System.nanoTime();
		long remainingOperationNanos = operationDeadline - now;
		long remainingAnalysisNanos = analysisDeadline - now;
		long remainingNanos = Math.min(remainingOperationNanos, remainingAnalysisNanos);
		OutputLine outputLine = remainingNanos > 0
				? output.poll(remainingNanos, TimeUnit.NANOSECONDS)
				: null;

		if (outputLine == null) {
			ensureAnalysisTimeRemaining(analysisDeadline, analysisStartedAt, operation);
			throw new StockfishTimeoutException("Timed out waiting for Stockfish response");
		}
		ensureAnalysisTimeRemaining(analysisDeadline, analysisStartedAt, operation);
		if (outputLine.error() != null) {
			throw outputLine.error();
		}
		if (outputLine.endOfStream()) {
			throw new IOException("Stockfish closed its output stream");
		}

		return outputLine.line();
	}

	private AnalysisTimeoutException analysisTimeout(long analysisStartedAt, String operation) {
		long elapsed = elapsedMillis(analysisStartedAt);
		String message = "Chess analysis exceeded its overall timeout after " + elapsed
				+ " ms while " + operation + ".";
		LOGGER.warn(message);
		return new AnalysisTimeoutException(message);
	}

	private long deadlineAfter(long startedAt, long timeoutMillis) {
		return startedAt + TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
	}

	private long earlierDeadline(long first, long second) {
		return first - second <= 0 ? first : second;
	}

	private long remainingNanos(long deadline) {
		return deadline - System.nanoTime();
	}

	private long elapsedMillis(long startedAt) {
		return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
	}

	ChessEvaluation extractEvaluation(String line) throws IOException {
		String[] parts = line.split("\\s+");

		for (int i = 0; i < parts.length - 2; i++) {
			if (!"score".equals(parts[i])) {
				continue;
			}

			try {
				if ("cp".equals(parts[i + 1])) {
					return ChessEvaluation.centipawns(Integer.parseInt(parts[i + 2]));
				}
				if ("mate".equals(parts[i + 1])) {
					int mateIn = Integer.parseInt(parts[i + 2]);
					if (mateIn == 0) {
						throw new IOException("Stockfish returned a terminal mate score for a non-terminal position");
					}
					return ChessEvaluation.mate(mateIn);
				}
			} catch (NumberFormatException e) {
				throw new IOException("Stockfish returned an invalid evaluation", e);
			}
		}

		return null;
	}

	SearchInfo extractSearchInfo(String line) throws IOException {
		String[] parts = line.split("\\s+");
		int reportedDepth = -1;
		for (int index = 0; index < parts.length - 1; index++) {
			if ("depth".equals(parts[index])) {
				try {
					reportedDepth = Integer.parseInt(parts[index + 1]);
				} catch (NumberFormatException e) {
					return new SearchInfo(-1, null);
				}
			}
		}
		for (String part : parts) {
			if ("lowerbound".equals(part) || "upperbound".equals(part)) {
				return new SearchInfo(reportedDepth, null);
			}
		}
		return new SearchInfo(reportedDepth, extractEvaluation(line));
	}

	private void stopProcess(Process process) {
		if (process == null || !process.isAlive()) {
			return;
		}

		process.destroy();
		try {
			if (!process.waitFor(1, TimeUnit.SECONDS)) {
				process.destroyForcibly();
			}
		} catch (InterruptedException e) {
			process.destroyForcibly();
			Thread.currentThread().interrupt();
		}
	}

	private void closeReader(BufferedReader reader) {
		if (reader == null) {
			return;
		}
		try {
			reader.close();
		} catch (IOException e) {
			LOGGER.warn("Failed to close Stockfish output reader", e);
		}
	}

	public record PositionAnalysis(String bestMove, ChessEvaluation evaluation) {
	}

	public record PlayedMoveRequest(String fen, String playedMove) {
		public PlayedMoveRequest {
			if (fen == null || fen.isBlank() || playedMove == null || playedMove.isBlank()) {
				throw new IllegalArgumentException("Played-move request requires a FEN and UCI move");
			}
		}
	}

	public record MatchedMoveAnalysis(ChessEvaluation bestMoveScore, ChessEvaluation playedMoveScore,
			MatchedStatus status, String diagnostic) {
		private static MatchedMoveAnalysis unavailable(ChessEvaluation bestMoveScore, String diagnostic) {
			return new MatchedMoveAnalysis(bestMoveScore, null, MatchedStatus.UNAVAILABLE, diagnostic);
		}
	}

	public record AnalysisBatch(List<PositionAnalysis> positionAnalyses,
			Map<PlayedMoveRequest, MatchedMoveAnalysis> matchedMoveAnalyses) {
		public AnalysisBatch {
			positionAnalyses = List.copyOf(positionAnalyses);
			matchedMoveAnalyses = Map.copyOf(matchedMoveAnalyses);
		}
	}

	public enum MatchedStatus {
		AVAILABLE,
		MATE_COMPARISON,
		UNAVAILABLE
	}

	record SearchInfo(int depth, ChessEvaluation evaluation) {
	}

	record PositionState(ChessEvaluation.PositionStatus status, PositionAnalysis terminalAnalysis) {
	}

	private record OutputLine(String line, IOException error, boolean endOfStream) {
	}

	private record SearchResult(String bestMove, ChessEvaluation evaluation, String diagnostic) {
	}

	private static final class StockfishTimeoutException extends IOException {
		private StockfishTimeoutException(String message) {
			super(message);
		}
	}
}
