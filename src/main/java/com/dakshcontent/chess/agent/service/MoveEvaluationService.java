package com.dakshcontent.chess.agent.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.dakshcontent.chess.agent.dto.response.MoveAnalysis;

@Service
public class MoveEvaluationService {

	private static final double INACCURACY_THRESHOLD = 0.30;
	private static final double IMPORTANT_INACCURACY_THRESHOLD = 0.50;
	private static final double MISTAKE_THRESHOLD = 1.0;
	private static final double BLUNDER_THRESHOLD = 2.0;
	private static final double ALREADY_LOST_THRESHOLD = -2.0;
	private static final double BLUNDER_STARTING_ADVANTAGE = 1.5;
	private static final double BLUNDER_ENDING_ADVANTAGE = -1.5;
	private static final double TACTICAL_SWING_THRESHOLD = 2.0;
	private static final double IMPORTANT_TURNING_POINT_ADVANTAGE = 1.5;
	private static final double BRILLIANT_MAX_LOSS = 0.05;
	private static final double BRILLIANT_GAIN = 1.5;
	private static final double BRILLIANT_LOSING_POSITION_GAIN = 2.0;

	public ChessEvaluation normalizeForWhite(ChessEvaluation evaluation, String fen) {
		return evaluation.fromSideToWhitePerspective(isWhiteToMove(fen));
	}

	public Double calculateEvaluationLoss(ChessEvaluation before, ChessEvaluation after, boolean whiteMoved) {
		if (before.centipawns() == null || after.centipawns() == null) {
			return null;
		}

		int loss = whiteMoved
				? before.centipawns() - after.centipawns()
				: after.centipawns() - before.centipawns();
		return loss / 100.0;
	}

	public String classify(ChessEvaluation before, ChessEvaluation after, boolean whiteMoved,
			Double evaluationLoss, String playedMove, String bestMove) {
		if (after.isCheckmate()) {
			return "CHECKMATE";
		}

		if (after.isMate()) {
			boolean mateWinnerIsMover = after.mateWinnerIsWhite() == whiteMoved;
			if (mateWinnerIsMover) {
				if (before.isMate() && before.mateWinnerIsWhite() == whiteMoved
						&& Math.abs(after.mate()) > Math.abs(before.mate())) {
					return "MISTAKE";
				}
				return "FORCED_MATE";
			}
			if (!before.isMate()) {
				return "MISSED_MATE_ESCAPE";
			}
			if (before.mateWinnerIsWhite() == whiteMoved) {
				return "BLUNDER";
			}
			return "FORCED_MATE";
		}

		if (before.isMate()) {
			return before.mateWinnerIsWhite() == whiteMoved ? "BLUNDER" : "GOOD";
		}

		if (evaluationLoss == null || before.centipawns() == null || after.centipawns() == null) {
			return "GOOD";
		}

		double beforeForMover = (whiteMoved ? before.centipawns() : -before.centipawns()) / 100.0;
		double afterForMover = (whiteMoved ? after.centipawns() : -after.centipawns()) / 100.0;
		if (!after.isStalemate()
				&& isBrilliantMove(evaluationLoss, playedMove, bestMove, beforeForMover, afterForMover)) {
			return "BRILLIANT";
		}

		if (evaluationLoss < INACCURACY_THRESHOLD) {
			return "GOOD";
		}
		if (evaluationLoss < MISTAKE_THRESHOLD) {
			return "INACCURACY";
		}
		if (evaluationLoss < BLUNDER_THRESHOLD) {
			return "MISTAKE";
		}
		if (isGameChangingBlunder(beforeForMover, afterForMover)) {
			return "BLUNDER";
		}
		return "MISTAKE";
	}

	public List<MoveAnalysis> selectImportantMoments(List<MoveAnalysis> analyses) {
		Map<MoveKey, MoveAnalysis> fullAnalysisByMove = new LinkedHashMap<>();
		for (MoveAnalysis move : analyses) {
			fullAnalysisByMove.putIfAbsent(new MoveKey(move.moveNumber(), move.playedMove()), move);
		}

		return fullAnalysisByMove.values().stream()
				.filter(move -> isImportantMoment(move) || isTacticalTurningPoint(move))
				.toList();
	}

	private boolean isImportantMoment(MoveAnalysis move) {
		if ("CHECKMATE".equals(move.classification()) || "FORCED_MATE".equals(move.classification())
				|| "MISSED_MATE_ESCAPE".equals(move.classification())
				|| "BRILLIANT".equals(move.classification())
				|| "BLUNDER".equals(move.classification())) {
			return true;
		}
		if ("MISTAKE".equals(move.classification())) {
			return move.evaluationLoss() == null || move.evaluationLoss() >= MISTAKE_THRESHOLD;
		}
		return "INACCURACY".equals(move.classification())
				&& move.evaluationLoss() != null
				&& move.evaluationLoss() >= IMPORTANT_INACCURACY_THRESHOLD;
	}

	private boolean isTacticalTurningPoint(MoveAnalysis move) {
		if (move.evaluationBefore() == null || move.evaluationAfter() == null) {
			return false;
		}

		double before = move.evaluationBefore();
		double after = move.evaluationAfter();
		return ((before >= IMPORTANT_TURNING_POINT_ADVANTAGE
				&& after <= -IMPORTANT_TURNING_POINT_ADVANTAGE)
				|| (before <= -IMPORTANT_TURNING_POINT_ADVANTAGE
						&& after >= IMPORTANT_TURNING_POINT_ADVANTAGE))
				&& Math.abs(after - before) >= TACTICAL_SWING_THRESHOLD;
	}

	private boolean isGameChangingBlunder(double beforeForMover, double afterForMover) {
		if (beforeForMover <= ALREADY_LOST_THRESHOLD) {
			return false;
		}
		return (beforeForMover >= BLUNDER_STARTING_ADVANTAGE
				&& afterForMover <= BLUNDER_ENDING_ADVANTAGE)
				|| (afterForMover <= ALREADY_LOST_THRESHOLD);
	}

	private record MoveKey(int moveNumber, String playedMove) {
	}

	private boolean isBrilliantMove(double loss, String playedMove, String bestMove,
			double beforeEvaluation, double afterEvaluation) {
		if (loss > BRILLIANT_MAX_LOSS || playedMove.equals(bestMove)) {
			return false;
		}
		if (afterEvaluation - beforeEvaluation >= BRILLIANT_GAIN && beforeEvaluation <= 1.0) {
			return true;
		}
		return afterEvaluation - beforeEvaluation >= BRILLIANT_LOSING_POSITION_GAIN && beforeEvaluation < 0;
	}

	private boolean isWhiteToMove(String fen) {
		String[] fields = fen.split("\\s+");
		if (fields.length < 2 || (!"w".equals(fields[1]) && !"b".equals(fields[1]))) {
			throw new IllegalArgumentException("Invalid FEN side-to-move field");
		}
		return "w".equals(fields[1]);
	}
}
