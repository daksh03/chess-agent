package com.dakshcontent.chess.agent.dto.response;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonInclude;

public record CompactChessAnalysisResponse(String whitePlayer, String blackPlayer, String result, String date,
		String event, String site, int totalPlies, Map<String, Integer> classificationCounts,
		List<String> moves, List<ImportantMoment> importantMoments) {

	public static CompactChessAnalysisResponse from(ChessAnalysisResponse analysis) {
		List<String> moves = analysis.moves().stream()
				.map(MoveAnalysis::playedMove)
				.toList();
		Map<String, Integer> classificationCounts = new LinkedHashMap<>();
		for (MoveAnalysis move : analysis.moves()) {
			classificationCounts.merge(
					Objects.requireNonNull(move.classification(), "Move classification must be present"), 1,
					Integer::sum);
		}
		List<ImportantMoment> importantMoments = analysis.importantMoments().stream()
				.map(ImportantMoment::from)
				.toList();

		return new CompactChessAnalysisResponse(
				analysis.whitePlayer(), analysis.blackPlayer(), analysis.result(), analysis.date(),
				analysis.event(), analysis.site(), moves.size(),
				Collections.unmodifiableMap(classificationCounts), moves, importantMoments);
	}

	public record ImportantMoment(int ply, String move, String bestMove, String classification,
			@JsonInclude(JsonInclude.Include.NON_NULL) Double loss,
			@JsonInclude(JsonInclude.Include.NON_NULL) Integer mateBefore,
			@JsonInclude(JsonInclude.Include.NON_NULL) Integer mateAfter,
			@JsonInclude(JsonInclude.Include.NON_NULL) Integer bestMoveMate,
			@JsonInclude(JsonInclude.Include.NON_NULL) Integer playedMoveMate) {

		private static ImportantMoment from(MoveAnalysis move) {
			return new ImportantMoment(
					move.plyNumber(), move.playedMove(), move.bestMove(), move.classification(),
					move.matchedMoveLoss(), move.mateBefore(), move.mateAfter(),
					move.bestMoveMate(), move.playedMoveMate());
		}
	}
}
