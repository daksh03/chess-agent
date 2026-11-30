package com.dakshcontent.chess.agent.service;

import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.dakshcontent.chess.agent.dto.response.ChessAnalysisResponse;
import com.dakshcontent.chess.agent.dto.response.MoveAnalysis;
import com.github.bhlangonijr.chesslib.move.Move;
import com.github.bhlangonijr.chesslib.move.MoveList;

@Service
public class ChessAnalysisService {

	private final PgnService pgnService;
	private final StockfishService stockfishService;
	private final String playerName;

	public ChessAnalysisService(PgnService pgnService, StockfishService stockfishService,
			@Value("${chess.player-name}") String playerName) {

		this.pgnService = pgnService;
		this.stockfishService = stockfishService;
		this.playerName = playerName;
	}

	public ChessAnalysisResponse analyze(String pgn) {
		if (pgn == null || pgn.isBlank()) {
			throw new IllegalArgumentException("PGN must not be empty");
		}

		/*
		 * Get player names from PGN.
		 */
		String whitePlayer = pgnService.getHeader(pgn, "White");
		String blackPlayer = pgnService.getHeader(pgn, "Black");

		/*
		 * Determine which side belongs to the configured player.
		 */
		String playerColor;

		if (playerName.equalsIgnoreCase(whitePlayer)) {

			playerColor = "WHITE";

		} else if (playerName.equalsIgnoreCase(blackPlayer)) {

			playerColor = "BLACK";

		} else {

			throw new IllegalArgumentException("Configured player '" + playerName + "' was not found in PGN. "
					+ "White: " + whitePlayer + ", Black: " + blackPlayer);
		}

		// 1. Parse PGN
		MoveList moves = pgnService.parseMoves(pgn);

		// 2. Get positions BEFORE every move
		List<String> positionsBefore = pgnService.getPositionsBeforeMoves(moves);

		// 3. Get positions AFTER every move
		List<String> positionsAfter = pgnService.getPositions(moves);

		// Analyze both sets of positions in one Stockfish session.
		List<String> positionsToAnalyze = new ArrayList<>(positionsBefore);
		positionsToAnalyze.addAll(positionsAfter);
		List<StockfishService.PositionAnalysis> stockfishResults =
				stockfishService.analyzePositions(positionsToAnalyze);

		List<MoveAnalysis> analyses = new ArrayList<>();

		for (int i = 0; i < moves.size(); i++) {

			String fenBefore = positionsBefore.get(i);

			String fenAfter = positionsAfter.get(i);

			Move move = moves.get(i);

			String playedMove = move.toString();

			StockfishService.PositionAnalysis beforeAnalysis = stockfishResults.get(i);
			String bestMove = beforeAnalysis.bestMove();
			double beforeEvaluation = beforeAnalysis.evaluation();
			double afterEvaluation = stockfishResults.get(moves.size() + i).evaluation();
			boolean whiteMoved = isWhiteToMove(fenBefore);

			/*
			 * Stockfish evaluation is from the perspective of the side to move.
			 *
			 * First convert everything to White's perspective.
			 */
			double beforeWhite = toWhitePerspective(beforeEvaluation, fenBefore);

			double afterWhite = toWhitePerspective(afterEvaluation, fenAfter);

			/*
			 * Now convert both evaluations to the perspective of the player who made the
			 * move.
			 */
			double beforeForPlayer = toPlayerPerspective(beforeWhite, whiteMoved);

			double afterForPlayer = toPlayerPerspective(afterWhite, whiteMoved);

			/*
			 * Positive loss means the player's move made the position worse.
			 */
			double loss = beforeForPlayer - afterForPlayer;

			/*
			 * Convert centipawns to pawns.
			 */
			double beforePawns = beforeForPlayer / 100.0;

			double afterPawns = afterForPlayer / 100.0;

			double lossPawns = loss / 100.0;

			/*
			 * Check BRILLIANT before normal classification.
			 */
			String classification;

			if (isBrilliantMove(lossPawns, playedMove, bestMove, beforePawns, afterPawns)) {

				classification = "BRILLIANT";

			} else {

				classification = classifyMove(lossPawns, beforePawns, afterPawns);
			}

			analyses.add(new MoveAnalysis(i + 1, playedMove, bestMove, fenBefore, fenAfter, beforePawns, afterPawns,
					lossPawns, classification));
		}

		/*
		 * Select important moments belonging only to the configured player.
		 */
		List<MoveAnalysis> importantMoments = analyses.stream()
				.filter(move -> isPlayerMove(move.fenBefore(), playerColor)).filter(this::isImportantMoment)
				.sorted((a, b) -> Double.compare(b.evaluationLoss(), a.evaluationLoss())).limit(10)
				.sorted((a, b) -> Integer.compare(a.moveNumber(), b.moveNumber())).toList();

		/*
		 * Get remaining PGN metadata.
		 */
		String result = pgnService.getHeader(pgn, "Result");
		String date = pgnService.getHeader(pgn, "Date");
		String event = pgnService.getHeader(pgn, "Event");
		String site = pgnService.getHeader(pgn, "Site");

		return new ChessAnalysisResponse(whitePlayer, blackPlayer, result, date, event, site, analyses,
				importantMoments);
	}

	private boolean isPlayerMove(String fenBefore, String playerColor) {
		return isWhiteToMove(fenBefore) == "WHITE".equalsIgnoreCase(playerColor);
	}

	private boolean isWhiteToMove(String fen) {
		String[] fields = fen.split("\\s+");
		if (fields.length < 2 || (!"w".equals(fields[1]) && !"b".equals(fields[1]))) {
			throw new IllegalArgumentException("Invalid FEN side-to-move field");
		}
		return "w".equals(fields[1]);
	}

	private double toWhitePerspective(double evaluation, String fen) {
		return isWhiteToMove(fen) ? evaluation : -evaluation;
	}

	private double toPlayerPerspective(double whiteEvaluation, boolean whiteMoved) {
		return whiteMoved ? whiteEvaluation : -whiteEvaluation;
	}

	private String classifyMove(double loss, double beforeEvaluation, double afterEvaluation) {

		if (loss < 0.30) {
			return "GOOD";
		}

		if (beforeEvaluation <= -2.0 && afterEvaluation <= -2.0) {

			if (loss >= 2.0) {
				return "MISTAKE";
			}

			return "GOOD";
		}

		if (beforeEvaluation >= 1.5 && afterEvaluation <= -1.5) {
			return "BLUNDER";
		}

		if (beforeEvaluation > -1.5 && afterEvaluation <= -2.0) {
			return "BLUNDER";
		}

		if (loss >= 2.0) {
			return "MISTAKE";
		}

		if (loss >= 1.0) {
			return "MISTAKE";
		}

		if (loss >= 0.30) {
			return "INACCURACY";
		}

		return "GOOD";
	}

	private boolean isBrilliantMove(double loss, String playedMove, String bestMove, double beforeEvaluation,
			double afterEvaluation) {

		if (loss > 0.05) {
			return false;
		}

		if (playedMove.equals(bestMove)) {
			return false;
		}

		if (afterEvaluation - beforeEvaluation >= 1.5) {

			if (beforeEvaluation <= 1.0) {
				return true;
			}
		}

		if (afterEvaluation - beforeEvaluation >= 2.0 && beforeEvaluation < 0) {

			return true;
		}

		return false;
	}

	private boolean isImportantMoment(MoveAnalysis move) {

		if ("BRILLIANT".equals(move.classification())) {
			return true;
		}

		if ("BLUNDER".equals(move.classification())) {
			return true;
		}

		if ("MISTAKE".equals(move.classification()) && move.evaluationLoss() >= 1.0) {

			return true;
		}

		if ("INACCURACY".equals(move.classification()) && move.evaluationLoss() >= 0.50) {

			return true;
		}

		return false;
	}
}