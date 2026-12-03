package com.dakshcontent.chess.agent.service;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.github.bhlangonijr.chesslib.Board;

@Service
public class StockfishService {

	private final String stockfishPath;
	private final int depth;
	private final long timeoutMs;

	public StockfishService(@Value("${stockfish.path}") String stockfishPath,
			@Value("${stockfish.depth}") int depth, @Value("${stockfish.timeout-ms:120000}") long timeoutMs) {
		if (stockfishPath == null || stockfishPath.isBlank()) {
			throw new IllegalArgumentException("Stockfish path must not be empty");
		}
		if (depth <= 0) {
			throw new IllegalArgumentException("Stockfish depth must be positive");
		}
		if (timeoutMs <= 0) {
			throw new IllegalArgumentException("Stockfish timeout must be positive");
		}
		this.stockfishPath = stockfishPath;
		this.depth = depth;
		this.timeoutMs = timeoutMs;
	}

	public List<PositionAnalysis> analyzePositions(List<String> positions) {
		if (positions.isEmpty()) {
			return List.of();
		}

		List<PositionState> positionStates = new ArrayList<>(positions.size());
		boolean allPositionsTerminal = true;
		for (String fen : positions) {
			PositionState positionState = getPositionState(fen);
			positionStates.add(positionState);
			allPositionsTerminal &= positionState.terminalAnalysis() != null;
		}
		if (allPositionsTerminal) {
			return positionStates.stream().map(PositionState::terminalAnalysis).toList();
		}

		Process process = null;
		List<PositionAnalysis> results = new ArrayList<>(positions.size());

		try {
			process = startStockfish();

			try (BufferedWriter writer = new BufferedWriter(
					new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8));
					BufferedReader reader = new BufferedReader(
							new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
				BlockingQueue<OutputLine> output = new LinkedBlockingQueue<>();
				startOutputReader(reader, output);
				initialize(writer, output);

				for (int i = 0; i < positions.size(); i++) {
					PositionState positionState = positionStates.get(i);
					PositionAnalysis analysis = positionState.terminalAnalysis() == null
							? analyzePosition(writer, output, positions.get(i))
							: positionState.terminalAnalysis();
					results.add(new PositionAnalysis(analysis.bestMove(),
							analysis.evaluation().withPositionStatus(positionState.status())));
				}

				sendCommand(writer, "quit");
			}

			return List.copyOf(results);
		} catch (IOException e) {
			throw new IllegalStateException("Failed to communicate with Stockfish", e);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("Interrupted while communicating with Stockfish", e);
		} finally {
			stopProcess(process);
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

	private void initialize(BufferedWriter writer, BlockingQueue<OutputLine> output)
			throws IOException, InterruptedException {
		sendCommand(writer, "uci");
		waitFor(output, "uciok");

		sendCommand(writer, "isready");
		waitFor(output, "readyok");
	}

	private PositionAnalysis analyzePosition(BufferedWriter writer, BlockingQueue<OutputLine> output, String fen)
			throws IOException, InterruptedException {
		sendCommand(writer, "position fen " + fen);
		sendCommand(writer, "go depth " + depth);

		long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
		String bestMove = null;
		ChessEvaluation evaluation = null;
		int evaluationDepth = -1;

		while (bestMove == null) {
			String line = readLine(output, deadline);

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

		if (evaluation == null) {
			throw new IOException("Stockfish did not return an exact evaluation at depth " + depth);
		}

		return new PositionAnalysis(bestMove, evaluation);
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

	private void waitFor(BlockingQueue<OutputLine> output, String expected)
			throws IOException, InterruptedException {
		long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
		while (!expected.equals(readLine(output, deadline))) {
			// Continue until Stockfish signals that it is ready.
		}
	}

	private String readLine(BlockingQueue<OutputLine> output, long deadline)
			throws IOException, InterruptedException {
		long remainingNanos = deadline - System.nanoTime();
		OutputLine outputLine = remainingNanos > 0
				? output.poll(remainingNanos, TimeUnit.NANOSECONDS)
				: null;

		if (outputLine == null) {
			throw new IOException("Timed out waiting for Stockfish response");
		}
		if (outputLine.error() != null) {
			throw outputLine.error();
		}
		if (outputLine.endOfStream()) {
			throw new IOException("Stockfish closed its output stream");
		}

		return outputLine.line();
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

	public record PositionAnalysis(String bestMove, ChessEvaluation evaluation) {
	}

	record SearchInfo(int depth, ChessEvaluation evaluation) {
	}

	record PositionState(ChessEvaluation.PositionStatus status, PositionAnalysis terminalAnalysis) {
	}

	private record OutputLine(String line, IOException error, boolean endOfStream) {
	}
}
