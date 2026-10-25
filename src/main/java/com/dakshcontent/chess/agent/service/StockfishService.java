package com.dakshcontent.chess.agent.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.*;
import java.util.ArrayList;
import java.util.List;

@Service
public class StockfishService {

	private final String stockfishPath;
	private final int depth;

	public StockfishService(@Value("${stockfish.path}") String stockfishPath, @Value("${stockfish.depth}") int depth) {
		this.stockfishPath = stockfishPath;
		this.depth = depth;
	}

	public List<String> analyzePositions(List<String> positions) {

		List<String> results = new ArrayList<>();

		Process process = null;

		try {

			process = startStockfish();

			BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(process.getOutputStream()));

			BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));

			initialize(writer, reader);

			for (String fen : positions) {

				StockfishResult result = analyzePosition(writer, reader, fen);

				results.add(result.bestMove() + "|" + result.evaluation());
			}

			sendCommand(writer, "quit");

			process.waitFor();

			return results;

		} catch (Exception e) {

			throw new RuntimeException("Failed to communicate with Stockfish", e);

		} finally {

			if (process != null && process.isAlive()) {
				process.destroy();
			}
		}
	}

	public List<Double> evaluatePositions(List<String> positions) {

		List<Double> results = new ArrayList<>();

		Process process = null;

		try {

			process = startStockfish();

			BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(process.getOutputStream()));

			BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));

			initialize(writer, reader);

			for (String fen : positions) {

				StockfishResult result = analyzePosition(writer, reader, fen);

				results.add(result.evaluation());
			}

			sendCommand(writer, "quit");

			process.waitFor();

			return results;

		} catch (Exception e) {

			throw new RuntimeException("Failed to communicate with Stockfish", e);

		} finally {

			if (process != null && process.isAlive()) {
				process.destroy();
			}
		}
	}

	private Process startStockfish() throws IOException {

		return new ProcessBuilder(stockfishPath).redirectErrorStream(true).start();
	}

	private void initialize(BufferedWriter writer, BufferedReader reader) throws IOException {

		sendCommand(writer, "uci");
		waitFor(reader, "uciok");

		sendCommand(writer, "isready");
		waitFor(reader, "readyok");
	}

	private StockfishResult analyzePosition(BufferedWriter writer, BufferedReader reader, String fen)
			throws IOException {

		sendCommand(writer, "position fen " + fen);

		sendCommand(writer, "go depth " + depth);

		String bestMove = null;
		Double evaluation = null;

		String line;

		while ((line = reader.readLine()) != null) {

			System.out.println("Stockfish: " + line);

			if (line.startsWith("info") && line.contains("score")) {

				evaluation = extractEvaluation(line);
			}

			if (line.startsWith("bestmove")) {

				String[] parts = line.split(" ");

				if (parts.length >= 2) {
					bestMove = parts[1];
				}

				break;
			}
		}

		if (bestMove == null) {
			throw new IOException("Stockfish did not return a best move");
		}

		if (evaluation == null) {
			throw new IOException("Stockfish did not return an evaluation");
		}

		return new StockfishResult(bestMove, evaluation);
	}

	private void sendCommand(BufferedWriter writer, String command) throws IOException {

		writer.write(command);
		writer.newLine();
		writer.flush();
	}

	private void waitFor(BufferedReader reader, String expected) throws IOException {

		String line;

		while ((line = reader.readLine()) != null) {

			if (line.equals(expected)) {
				return;
			}
		}

		throw new IOException("Stockfish did not return: " + expected);
	}

	private record StockfishResult(String bestMove, double evaluation) {
	}
	private Double extractEvaluation(String line) {

	    String[] parts = line.split(" ");

	    for (int i = 0; i < parts.length - 2; i++) {

	        if ("score".equals(parts[i])) {

	            if ("cp".equals(parts[i + 1])) {
	                return Double.parseDouble(parts[i + 2]);
	            }

	            if ("mate".equals(parts[i + 1])) {

	                int mateIn =
	                        Integer.parseInt(parts[i + 2]);

	                if (mateIn > 0) {
	                    return 100000.0 - mateIn;
	                }

	                return -100000.0 - mateIn;
	            }
	        }
	    }

	    return null;
	}
}