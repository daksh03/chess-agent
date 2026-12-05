package com.dakshcontent.chess.agent.dto.response;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonInclude;

public record CompactChessAnalysisResponse(String whitePlayer, String blackPlayer, String result, String date,
		String event, String site, int totalPlies, Map<String, Integer> classificationCounts,
		List<Integer> importantMomentPlies, List<CompactMoveAnalysis> moves) {

	public static CompactChessAnalysisResponse from(ChessAnalysisResponse analysis) {
		List<CompactMoveAnalysis> moves = analysis.moves().stream()
				.map(CompactMoveAnalysis::from)
				.toList();
		Map<String, Integer> classificationCounts = new LinkedHashMap<>();
		for (MoveAnalysis move : analysis.moves()) {
			classificationCounts.merge(
					Objects.requireNonNull(move.classification(), "Move classification must be present"), 1,
					Integer::sum);
		}
		List<Integer> importantMomentPlies = analysis.importantMoments().stream()
				.map(MoveAnalysis::plyNumber)
				.toList();

		return new CompactChessAnalysisResponse(
				analysis.whitePlayer(), analysis.blackPlayer(), analysis.result(), analysis.date(),
				analysis.event(), analysis.site(), moves.size(),
				Collections.unmodifiableMap(classificationCounts), importantMomentPlies, moves);
	}

	public record CompactMoveAnalysis(int plyNumber, int fullMoveNumber, String movingColor, String playedMove,
			String bestMove, String classification, Double matchedMoveLoss, String matchedEvaluationStatus,
			@JsonInclude(JsonInclude.Include.NON_NULL) Integer mateBefore,
			@JsonInclude(JsonInclude.Include.NON_NULL) Integer mateAfter,
			@JsonInclude(JsonInclude.Include.NON_NULL) Integer bestMoveMate,
			@JsonInclude(JsonInclude.Include.NON_NULL) Integer playedMoveMate) {

		private static CompactMoveAnalysis from(MoveAnalysis move) {
			return new CompactMoveAnalysis(
					move.plyNumber(), move.fullMoveNumber(), move.movingColor(), move.playedMove(),
					move.bestMove(), move.classification(), move.matchedMoveLoss(),
					move.matchedEvaluationStatus(), move.mateBefore(), move.mateAfter(),
					move.bestMoveMate(), move.playedMoveMate());
		}
	}
}
