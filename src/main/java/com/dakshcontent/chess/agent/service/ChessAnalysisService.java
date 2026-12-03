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
	private final MoveEvaluationService moveEvaluationService;
	private final String playerName;

	public ChessAnalysisService(PgnService pgnService, StockfishService stockfishService,
			MoveEvaluationService moveEvaluationService, @Value("${chess.player-name}") String playerName) {

		this.pgnService = pgnService;
		this.stockfishService = stockfishService;
		this.moveEvaluationService = moveEvaluationService;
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
		boolean playerIsWhite;

		if (playerName.equalsIgnoreCase(whitePlayer)) {
			playerIsWhite = true;
		} else if (playerName.equalsIgnoreCase(blackPlayer)) {
			playerIsWhite = false;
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
			ChessEvaluation beforeEvaluation = moveEvaluationService.normalizeForWhite(
					beforeAnalysis.evaluation(), fenBefore);
			ChessEvaluation afterEvaluation = moveEvaluationService.normalizeForWhite(
					stockfishResults.get(moves.size() + i).evaluation(), fenAfter);
			boolean whiteMoved = isWhiteToMove(fenBefore);

			Double lossPawns = moveEvaluationService.calculateEvaluationLoss(
					beforeEvaluation, afterEvaluation, whiteMoved);
			String classification = moveEvaluationService.classify(
					beforeEvaluation, afterEvaluation, whiteMoved, lossPawns, playedMove, bestMove);

			analyses.add(new MoveAnalysis(i + 1, playedMove, bestMove, fenBefore, fenAfter,
					beforeEvaluation.evaluationInPawns(), afterEvaluation.evaluationInPawns(), lossPawns,
					classification, beforeEvaluation.mate(), afterEvaluation.mate(),
					beforeEvaluation.status().name(), afterEvaluation.status().name()));
		}

		List<MoveAnalysis> importantMoments =
				moveEvaluationService.selectImportantMoments(analyses, playerIsWhite);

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

	private boolean isWhiteToMove(String fen) {
		String[] fields = fen.split("\\s+");
		if (fields.length < 2 || (!"w".equals(fields[1]) && !"b".equals(fields[1]))) {
			throw new IllegalArgumentException("Invalid FEN side-to-move field");
		}
		return "w".equals(fields[1]);
	}
}