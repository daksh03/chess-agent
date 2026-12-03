package com.dakshcontent.chess.agent.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.dakshcontent.chess.agent.dto.response.ChessAnalysisResponse;
import com.dakshcontent.chess.agent.dto.response.MoveAnalysis;
import com.github.bhlangonijr.chesslib.Board;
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
		if (!playerName.equalsIgnoreCase(whitePlayer) && !playerName.equalsIgnoreCase(blackPlayer)) {
			throw new IllegalArgumentException("Configured player '" + playerName + "' was not found in PGN. "
					+ "White: " + whitePlayer + ", Black: " + blackPlayer);
		}

		// 1. Parse PGN
		MoveList moves = pgnService.parseMoves(pgn);

		// 2. Get positions BEFORE every move
		List<String> positionsBefore = pgnService.getPositionsBeforeMoves(moves);

		// 3. Get positions AFTER every move
		List<String> positionsAfter = pgnService.getPositions(moves);

		// Search each exact position once so adjacent moves share identical evaluations.
		Map<String, StockfishService.PositionAnalysis> analysesByFen = analyzeUniquePositions(
				positionsBefore, positionsAfter);
		validateMovePositions(moves, positionsBefore, positionsAfter, analysesByFen);

		List<MoveAnalysis> analyses = new ArrayList<>();

		for (int i = 0; i < moves.size(); i++) {

			String fenBefore = positionsBefore.get(i);

			String fenAfter = positionsAfter.get(i);

			Move move = moves.get(i);

			String playedMove = move.toString();

			StockfishService.PositionAnalysis beforeAnalysis = analysesByFen.get(fenBefore);
			String bestMove = beforeAnalysis.bestMove();
			ChessEvaluation beforeEvaluation = moveEvaluationService.normalizeForWhite(
					beforeAnalysis.evaluation(), fenBefore);
			ChessEvaluation afterEvaluation = moveEvaluationService.normalizeForWhite(
					analysesByFen.get(fenAfter).evaluation(), fenAfter);
			boolean whiteMoved = isWhiteToMove(fenBefore);

			Double lossPawns = moveEvaluationService.calculateEvaluationLoss(
					beforeEvaluation, afterEvaluation, whiteMoved);
			String classification = moveEvaluationService.classify(
					beforeEvaluation, afterEvaluation, whiteMoved, lossPawns, playedMove, bestMove);

			int plyNumber = i + 1;
			analyses.add(new MoveAnalysis(plyNumber, playedMove, bestMove, fenBefore, fenAfter,
					beforeEvaluation.evaluationInPawns(), afterEvaluation.evaluationInPawns(), lossPawns,
					classification, beforeEvaluation.mate(), afterEvaluation.mate(),
					beforeEvaluation.status().name(), afterEvaluation.status().name()));
		}

		List<MoveAnalysis> importantMoments = moveEvaluationService.selectImportantMoments(analyses);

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

	private Map<String, StockfishService.PositionAnalysis> analyzeUniquePositions(
			List<String> positionsBefore, List<String> positionsAfter) {
		Set<String> uniquePositionSet = new LinkedHashSet<>(positionsBefore);
		uniquePositionSet.addAll(positionsAfter);
		List<String> uniquePositions = new ArrayList<>(uniquePositionSet);
		List<StockfishService.PositionAnalysis> results = stockfishService.analyzePositions(uniquePositions);
		if (results.size() != uniquePositions.size()) {
			throw new IllegalStateException("Stockfish returned a different number of position analyses than requested");
		}
		Map<String, StockfishService.PositionAnalysis> analysesByFen = new LinkedHashMap<>();
		for (int index = 0; index < uniquePositions.size(); index++) {
			if (results.get(index) == null) {
				throw new IllegalStateException("Stockfish returned an empty analysis for a requested position");
			}
			analysesByFen.put(uniquePositions.get(index), results.get(index));
		}
		return analysesByFen;
	}

	private void validateMovePositions(MoveList moves, List<String> positionsBefore, List<String> positionsAfter,
			Map<String, StockfishService.PositionAnalysis> analysesByFen) {
		for (int index = 0; index < moves.size(); index++) {
			String fenBefore = positionsBefore.get(index);
			String fenAfter = positionsAfter.get(index);
			if (index > 0 && !positionsAfter.get(index - 1).equals(fenBefore)) {
				throw new IllegalStateException("PGN positions are not continuous before ply " + (index + 1));
			}

			Board board = new Board();
			board.loadFromFen(fenBefore);
			List<Move> legalMoves = board.legalMoves();
			String playedMoveUci = moves.get(index).toString();
			Move playedMove = legalMoves.stream()
					.filter(move -> move.toString().equals(playedMoveUci))
					.findFirst()
					.orElseThrow(() -> new IllegalStateException(
							"PGN move " + playedMoveUci + " is illegal in its before-position"));
			StockfishService.PositionAnalysis analysis = analysesByFen.get(fenBefore);
			if (analysis == null || analysis.bestMove() == null
					|| legalMoves.stream().noneMatch(move -> move.toString().equals(analysis.bestMove()))) {
				throw new IllegalStateException("Stockfish returned an illegal best move for ply " + (index + 1));
			}

			board.doMove(playedMove);
			if (!board.getFen().equals(fenAfter)) {
				throw new IllegalStateException("Applying PGN move " + playedMove
						+ " does not produce the reported after-position at ply " + (index + 1));
			}
		}
	}

	private boolean isWhiteToMove(String fen) {
		String[] fields = fen.split("\\s+");
		if (fields.length < 2 || (!"w".equals(fields[1]) && !"b".equals(fields[1]))) {
			throw new IllegalArgumentException("Invalid FEN side-to-move field");
		}
		return "w".equals(fields[1]);
	}
}