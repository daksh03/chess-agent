package com.dakshcontent.chess.agent.dto.response;

import java.util.List;
import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonInclude;

public record CompactChessAnalysisResponse(String pgn, List<ImportantMoment> importantMoments) {

	public static CompactChessAnalysisResponse from(String pgn, ChessAnalysisResponse analysis) {
		List<ImportantMoment> importantMoments = analysis.importantMoments().stream()
				.map(ImportantMoment::from)
				.toList();
		return new CompactChessAnalysisResponse(pgn, importantMoments);
	}

	@JsonInclude(JsonInclude.Include.NON_EMPTY)
	public record ImportantMoment(int ply,
			@JsonInclude(JsonInclude.Include.NON_EMPTY) String bestMove, String classification,
			@JsonInclude(JsonInclude.Include.NON_NULL) Double loss,
			@JsonInclude(JsonInclude.Include.NON_NULL) Integer mateBefore,
			@JsonInclude(JsonInclude.Include.NON_NULL) Integer mateAfter,
			@JsonInclude(JsonInclude.Include.NON_NULL) Integer bestMoveMate,
			@JsonInclude(JsonInclude.Include.NON_NULL) Integer playedMoveMate) {

		private static ImportantMoment from(MoveAnalysis move) {
			String bestMove = move.bestMove();
			if (bestMove != null && (bestMove.isBlank() || "(none)".equals(bestMove)
					|| bestMove.equals(move.playedMove()))) {
				bestMove = null;
			}
			return new ImportantMoment(
					move.plyNumber(), bestMove,
					Objects.requireNonNull(move.classification(), "Move classification must be present"),
					move.matchedMoveLoss(), move.mateBefore(), move.mateAfter(),
					move.bestMoveMate(), move.playedMoveMate());
		}
	}
}
