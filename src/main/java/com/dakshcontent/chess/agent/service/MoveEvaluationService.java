package com.dakshcontent.chess.agent.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Service;

import com.dakshcontent.chess.agent.dto.response.MoveAnalysis;

@Service
public class MoveEvaluationService {

	private static final double INACCURACY_THRESHOLD = 0.30;
	private static final double IMPORTANT_INACCURACY_THRESHOLD = 0.50;
	private static final double MISTAKE_THRESHOLD = 1.0;
	private static final double SEVERE_LOSS_THRESHOLD = 2.0;
	private static final double BLUNDER_STARTING_ADVANTAGE = 1.5;
	private static final double BLUNDER_ENDING_ADVANTAGE = -1.5;
	private static final double BLUNDER_ENDING_LOSS = -2.0;
	private static final double LOSING_POSITION_THRESHOLD = -2.0;
	private static final double BRILLIANT_MAX_LOSS = 0.05;
	private static final double BRILLIANT_GAIN = 1.5;
	private static final double BRILLIANT_LOSING_POSITION_GAIN = 2.0;
	private static final int MAX_IMPORTANT_MOMENTS = 10;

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
			return after.mateWinnerIsWhite() == whiteMoved ? "CHECKMATE" : "BLUNDER";
		}

		if (after.isMate()) {
			boolean mateWinnerIsMover = after.mateWinnerIsWhite() == whiteMoved;
			if (mateWinnerIsMover) {
				if (before.isMate() && before.mateWinnerIsWhite() == after.mateWinnerIsWhite()
						&& Math.abs(after.mate()) > Math.abs(before.mate())) {
					return "MISTAKE";
				}
				return "FORCED_MATE";
			}
			if (!before.isMate() || before.mateWinnerIsWhite() != after.mateWinnerIsWhite()) {
				return "BLUNDER";
			}
			return mateMovedCloserToOpponent(before, after) ? "MISTAKE" : "GOOD";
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
		if (beforeForMover <= LOSING_POSITION_THRESHOLD
				&& afterForMover <= LOSING_POSITION_THRESHOLD) {
			return evaluationLoss >= SEVERE_LOSS_THRESHOLD ? "MISTAKE" : "GOOD";
		}
		if (beforeForMover >= BLUNDER_STARTING_ADVANTAGE
				&& afterForMover <= BLUNDER_ENDING_ADVANTAGE) {
			return "BLUNDER";
		}
		if (beforeForMover > BLUNDER_ENDING_ADVANTAGE
				&& afterForMover <= BLUNDER_ENDING_LOSS) {
			return "BLUNDER";
		}
		if (evaluationLoss < MISTAKE_THRESHOLD) {
			return "INACCURACY";
		}
		return "MISTAKE";
	}

	public List<MoveAnalysis> selectImportantMoments(List<MoveAnalysis> analyses, boolean playerIsWhite) {
		List<MoveAnalysis> candidates = analyses.stream()
				.filter(move -> isPlayerMove(move.fenBefore(), playerIsWhite))
				.filter(this::isImportantMoment)
				.sorted(Comparator.comparingInt(MoveAnalysis::moveNumber))
				.toList();

		List<MoveAnalysis> grouped = groupConsecutiveMoments(candidates);
		return grouped.stream()
				.sorted(Comparator.comparingInt(this::severity).reversed()
						.thenComparing(MoveAnalysis::evaluationLoss,
								Comparator.nullsLast(Comparator.reverseOrder()))
						.thenComparingInt(MoveAnalysis::moveNumber))
				.limit(MAX_IMPORTANT_MOMENTS)
				.sorted(Comparator.comparingInt(MoveAnalysis::moveNumber))
				.toList();
	}

	private boolean isImportantMoment(MoveAnalysis move) {
		if ("CHECKMATE".equals(move.classification()) || "FORCED_MATE".equals(move.classification())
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

	private List<MoveAnalysis> groupConsecutiveMoments(List<MoveAnalysis> candidates) {
		List<MoveAnalysis> grouped = new ArrayList<>();
		for (MoveAnalysis candidate : candidates) {
			if (!grouped.isEmpty()) {
				int lastIndex = grouped.size() - 1;
				MoveAnalysis previous = grouped.get(lastIndex);
				if (candidate.moveNumber() - previous.moveNumber() == 2 && sameTacticalSequence(previous, candidate)) {
					if (isMoreImportant(candidate, previous)) {
						grouped.set(lastIndex, candidate);
					}
					continue;
				}
			}
			grouped.add(candidate);
		}
		return grouped;
	}

	private boolean sameTacticalSequence(MoveAnalysis first, MoveAnalysis second) {
		boolean firstTactical = isMateClassification(first.classification())
				|| isErrorClassification(first.classification());
		boolean secondTactical = isMateClassification(second.classification())
				|| isErrorClassification(second.classification());
		return firstTactical && secondTactical;
	}

	private boolean isMoreImportant(MoveAnalysis candidate, MoveAnalysis current) {
		if (severity(candidate) != severity(current)) {
			return severity(candidate) > severity(current);
		}
		if (candidate.evaluationLoss() == null) {
			return false;
		}
		return current.evaluationLoss() == null
				|| candidate.evaluationLoss() > current.evaluationLoss();
	}

	private int severity(MoveAnalysis move) {
		return switch (move.classification()) {
			case "CHECKMATE" -> 5;
			case "FORCED_MATE" -> 4;
			case "BLUNDER" -> 3;
			case "BRILLIANT" -> 3;
			case "MISTAKE" -> 2;
			case "INACCURACY" -> 1;
			default -> 0;
		};
	}

	private boolean isMateClassification(String classification) {
		return "CHECKMATE".equals(classification) || "FORCED_MATE".equals(classification);
	}

	private boolean isErrorClassification(String classification) {
		return "BLUNDER".equals(classification) || "MISTAKE".equals(classification);
	}

	private boolean isPlayerMove(String fen, boolean playerIsWhite) {
		return isWhiteToMove(fen) == playerIsWhite;
	}

	private boolean isWhiteToMove(String fen) {
		String[] fields = fen.split("\\s+");
		if (fields.length < 2 || (!"w".equals(fields[1]) && !"b".equals(fields[1]))) {
			throw new IllegalArgumentException("Invalid FEN side-to-move field");
		}
		return "w".equals(fields[1]);
	}

	private boolean mateMovedCloserToOpponent(ChessEvaluation before, ChessEvaluation after) {
		return Math.abs(after.mate()) < Math.abs(before.mate());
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
}
