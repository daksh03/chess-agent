package com.dakshcontent.chess.agent.service;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.dakshcontent.chess.agent.dto.response.MoveAnalysis;

@Service
public class MoveEvaluationService {

	private static final double DEFAULT_INACCURACY_THRESHOLD = 0.30;
	private static final double DEFAULT_IMPORTANT_INACCURACY_THRESHOLD = 0.50;
	private static final double DEFAULT_MISTAKE_THRESHOLD = 1.0;
	private static final double DEFAULT_BLUNDER_THRESHOLD = 2.0;
	private static final double DEFAULT_ALREADY_LOST_THRESHOLD = -2.0;
	private static final double DEFAULT_BLUNDER_STARTING_ADVANTAGE = 1.5;
	private static final double DEFAULT_RETAINED_WINNING_ADVANTAGE = 0.5;
	private static final double DEFAULT_MATCHED_SCORE_TOLERANCE = 0.10;
	private static final double TACTICAL_SWING_THRESHOLD = 2.0;
	private static final double IMPORTANT_TURNING_POINT_ADVANTAGE = 1.5;
	private static final double BRILLIANT_MAX_LOSS = 0.05;
	private static final double BRILLIANT_GAIN = 1.5;
	private static final double BRILLIANT_LOSING_POSITION_GAIN = 2.0;

	private final double inaccuracyThreshold;
	private final double importantInaccuracyThreshold;
	private final double mistakeThreshold;
	private final double blunderThreshold;
	private final double alreadyLostThreshold;
	private final double blunderStartingAdvantage;
	private final double retainedWinningAdvantage;
	private final double matchedScoreTolerance;

	public MoveEvaluationService() {
		this(DEFAULT_INACCURACY_THRESHOLD, DEFAULT_IMPORTANT_INACCURACY_THRESHOLD,
				DEFAULT_MISTAKE_THRESHOLD, DEFAULT_BLUNDER_THRESHOLD, DEFAULT_ALREADY_LOST_THRESHOLD,
				DEFAULT_BLUNDER_STARTING_ADVANTAGE, DEFAULT_RETAINED_WINNING_ADVANTAGE,
				DEFAULT_MATCHED_SCORE_TOLERANCE);
	}

	public MoveEvaluationService(double inaccuracyThreshold, double importantInaccuracyThreshold,
			double mistakeThreshold, double blunderThreshold, double alreadyLostThreshold,
			double blunderStartingAdvantage, double retainedWinningAdvantage) {
		this(inaccuracyThreshold, importantInaccuracyThreshold, mistakeThreshold, blunderThreshold,
				alreadyLostThreshold, blunderStartingAdvantage, retainedWinningAdvantage,
				DEFAULT_MATCHED_SCORE_TOLERANCE);
	}

	@Autowired
	public MoveEvaluationService(
			@Value("${chess.classification.inaccuracy-threshold:0.30}") double inaccuracyThreshold,
			@Value("${chess.classification.important-inaccuracy-threshold:0.50}") double importantInaccuracyThreshold,
			@Value("${chess.classification.mistake-threshold:1.0}") double mistakeThreshold,
			@Value("${chess.classification.blunder-threshold:2.0}") double blunderThreshold,
			@Value("${chess.classification.already-lost-threshold:-2.0}") double alreadyLostThreshold,
			@Value("${chess.classification.winning-position-threshold:1.5}") double blunderStartingAdvantage,
			@Value("${chess.classification.retained-winning-advantage:0.5}") double retainedWinningAdvantage,
			@Value("${chess.classification.matched-score-tolerance:0.10}") double matchedScoreTolerance) {
		if (!Double.isFinite(inaccuracyThreshold) || !Double.isFinite(importantInaccuracyThreshold)
				|| !Double.isFinite(mistakeThreshold) || !Double.isFinite(blunderThreshold)
				|| !Double.isFinite(alreadyLostThreshold) || !Double.isFinite(blunderStartingAdvantage)
				|| !Double.isFinite(retainedWinningAdvantage) || !Double.isFinite(matchedScoreTolerance)) {
			throw new IllegalArgumentException("Classification thresholds must be finite numbers");
		}
		if (inaccuracyThreshold < 0 || mistakeThreshold <= inaccuracyThreshold
				|| blunderThreshold <= mistakeThreshold) {
			throw new IllegalArgumentException("Classification loss thresholds must be non-negative and increasing");
		}
		if (importantInaccuracyThreshold < inaccuracyThreshold
				|| importantInaccuracyThreshold >= mistakeThreshold) {
			throw new IllegalArgumentException(
					"Important-inaccuracy threshold must be at least the inaccuracy threshold and below mistake");
		}
		if (alreadyLostThreshold >= 0 || blunderStartingAdvantage <= 0
				|| retainedWinningAdvantage < 0 || retainedWinningAdvantage >= blunderStartingAdvantage
				|| matchedScoreTolerance < 0 || matchedScoreTolerance >= inaccuracyThreshold) {
			throw new IllegalArgumentException("Classification position thresholds are inconsistent");
		}
		this.inaccuracyThreshold = inaccuracyThreshold;
		this.importantInaccuracyThreshold = importantInaccuracyThreshold;
		this.mistakeThreshold = mistakeThreshold;
		this.blunderThreshold = blunderThreshold;
		this.alreadyLostThreshold = alreadyLostThreshold;
		this.blunderStartingAdvantage = blunderStartingAdvantage;
		this.retainedWinningAdvantage = retainedWinningAdvantage;
		this.matchedScoreTolerance = matchedScoreTolerance;
	}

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

	public Double calculateMatchedMoveLoss(
			ChessEvaluation bestMoveScore, ChessEvaluation playedMoveScore, boolean whiteMoved) {
		if (bestMoveScore == null || playedMoveScore == null
				|| bestMoveScore.centipawns() == null || playedMoveScore.centipawns() == null) {
			return null;
		}

		int moverPerspectiveBest = whiteMoved
				? bestMoveScore.centipawns()
				: -bestMoveScore.centipawns();
		int moverPerspectivePlayed = whiteMoved
				? playedMoveScore.centipawns()
				: -playedMoveScore.centipawns();
		return (moverPerspectiveBest - moverPerspectivePlayed) / 100.0;
	}

	public String classify(ChessEvaluation before, ChessEvaluation after, boolean whiteMoved,
			Double evaluationLoss, String playedMove, String bestMove) {
		String mateClassification = classifyPositionMate(before, after, whiteMoved);
		if (mateClassification != null) {
			return mateClassification;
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

		if (evaluationLoss < inaccuracyThreshold) {
			return "GOOD";
		}
		if (evaluationLoss < mistakeThreshold) {
			return "INACCURACY";
		}
		if (evaluationLoss < blunderThreshold) {
			return "MISTAKE";
		}
		if (isGameChangingBlunder(beforeForMover, afterForMover)) {
			return "BLUNDER";
		}
		return "MISTAKE";
	}

	public String classifyMatched(ChessEvaluation beforePosition, ChessEvaluation afterPosition,
			ChessEvaluation bestMoveScore, ChessEvaluation playedMoveScore, boolean whiteMoved,
			StockfishService.MatchedStatus matchedStatus, Double matchedMoveLoss,
			String playedMove, String bestMove) {
		if (afterPosition.isCheckmate()) {
			return "CHECKMATE";
		}
		if (afterPosition.isMate()) {
			return classifyPositionMate(beforePosition, afterPosition, whiteMoved);
		}
		if (matchedStatus == null || matchedStatus == StockfishService.MatchedStatus.UNAVAILABLE) {
			return "UNAVAILABLE";
		}
		if (bestMoveScore != null && playedMoveScore != null
				&& (bestMoveScore.isMate() || playedMoveScore.isMate())) {
			return classifyMatchedMate(bestMoveScore, playedMoveScore, whiteMoved);
		}
		if (bestMoveScore == null || playedMoveScore == null) {
			return "UNAVAILABLE";
		}
		if (matchedMoveLoss == null
				|| bestMoveScore.centipawns() == null || playedMoveScore.centipawns() == null) {
			return "UNAVAILABLE";
		}
		if (matchedMoveLoss < 0) {
			return "INCONCLUSIVE";
		}
		if (matchedMoveLoss <= matchedScoreTolerance) {
			return "GOOD";
		}

		double bestForMover = (whiteMoved
				? bestMoveScore.centipawns()
				: -bestMoveScore.centipawns()) / 100.0;
		double playedForMover = (whiteMoved
				? playedMoveScore.centipawns()
				: -playedMoveScore.centipawns()) / 100.0;
		if (!afterPosition.isStalemate()
				&& isBrilliantMove(matchedMoveLoss, playedMove, bestMove, bestForMover, playedForMover)) {
			return "BRILLIANT";
		}
		if (matchedMoveLoss < inaccuracyThreshold) {
			return "GOOD";
		}
		if (matchedMoveLoss < mistakeThreshold) {
			return "INACCURACY";
		}
		if (matchedMoveLoss < blunderThreshold) {
			return "MISTAKE";
		}
		return isGameChangingBlunder(bestForMover, playedForMover) ? "BLUNDER" : "MISTAKE";
	}

	private String classifyPositionMate(
			ChessEvaluation before, ChessEvaluation after, boolean whiteMoved) {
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
		return null;
	}

	private String classifyMatchedMate(
			ChessEvaluation bestMoveScore, ChessEvaluation playedMoveScore, boolean whiteMoved) {
		if (bestMoveScore.isMate() && playedMoveScore.isMate()) {
			boolean bestWinsForMover = bestMoveScore.mateWinnerIsWhite() == whiteMoved;
			boolean playedWinsForMover = playedMoveScore.mateWinnerIsWhite() == whiteMoved;
			if (bestWinsForMover && !playedWinsForMover) {
				return "BLUNDER";
			}
			if (!playedWinsForMover) {
				return "MISSED_MATE_ESCAPE";
			}
			if (bestWinsForMover && Math.abs(playedMoveScore.mate()) > Math.abs(bestMoveScore.mate())) {
				return "MISTAKE";
			}
			return "FORCED_MATE";
		}
		if (bestMoveScore.isMate()) {
			return bestMoveScore.mateWinnerIsWhite() == whiteMoved ? "MISSED_MATE" : "GOOD";
		}
		return playedMoveScore.mateWinnerIsWhite() == whiteMoved ? "FORCED_MATE" : "MISSED_MATE_ESCAPE";
	}

	public List<MoveAnalysis> selectImportantMoments(List<MoveAnalysis> analyses) {
		Map<MoveKey, MoveAnalysis> fullAnalysisByMove = new LinkedHashMap<>();
		for (MoveAnalysis move : analyses) {
			fullAnalysisByMove.putIfAbsent(new MoveKey(move.plyNumber(), move.playedMove()), move);
		}

		return fullAnalysisByMove.values().stream()
				.sorted(Comparator.comparingInt(MoveAnalysis::plyNumber))
				.filter(move -> isImportantMoment(move) || isTacticalTurningPoint(move))
				.toList();
	}

	private boolean isImportantMoment(MoveAnalysis move) {
		if ("CHECKMATE".equals(move.classification()) || "FORCED_MATE".equals(move.classification())
				|| "MISSED_MATE_ESCAPE".equals(move.classification())
				|| "MISSED_MATE".equals(move.classification())
				|| "BRILLIANT".equals(move.classification())
				|| "BLUNDER".equals(move.classification())) {
			return true;
		}
		if ("MISTAKE".equals(move.classification())) {
			if (!hasMatchedEvaluation(move)) {
				return true;
			}
			Double loss = move.matchedMoveLoss();
			return loss == null || loss >= mistakeThreshold;
		}
		return "INACCURACY".equals(move.classification())
				&& hasMatchedEvaluation(move)
				&& move.matchedMoveLoss() != null
				&& move.matchedMoveLoss() >= importantInaccuracyThreshold;
	}

	private boolean hasMatchedEvaluation(MoveAnalysis move) {
		return "AVAILABLE".equals(move.matchedEvaluationStatus())
				|| "MATE_COMPARISON".equals(move.matchedEvaluationStatus());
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
		if (beforeForMover <= alreadyLostThreshold) {
			return false;
		}
		return (beforeForMover >= blunderStartingAdvantage
				&& afterForMover <= retainedWinningAdvantage)
				|| (afterForMover <= alreadyLostThreshold);
	}

	private record MoveKey(int plyNumber, String playedMove) {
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
