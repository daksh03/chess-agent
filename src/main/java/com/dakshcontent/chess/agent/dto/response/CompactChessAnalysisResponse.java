package com.dakshcontent.chess.agent.dto.response;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonInclude;

public record CompactChessAnalysisResponse(Game game, int totalPlies, Map<String, Integer> classificationCounts,
		List<String> moves, List<ImportantMoment> importantMoments) {

	public static CompactChessAnalysisResponse from(ChessAnalysisResponse analysis, String whiteElo,
			String blackElo, String termination) {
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
				.map(move -> ImportantMoment.from(move, moves))
				.toList();

		return new CompactChessAnalysisResponse(
				new Game(optional(analysis.whitePlayer()), optional(analysis.blackPlayer()),
						rating(whiteElo), rating(blackElo), optional(analysis.result()),
						optional(analysis.date()), optional(analysis.event()), optional(analysis.site()),
						optional(termination)),
				moves.size(), Collections.unmodifiableMap(classificationCounts), moves, importantMoments);
	}

	private static String optional(String value) {
		return value == null || value.isBlank() ? null : value;
	}

	private static Integer rating(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		try {
			return Integer.valueOf(value.trim());
		} catch (NumberFormatException ignored) {
			return null;
		}
	}

	@JsonInclude(JsonInclude.Include.NON_EMPTY)
	public record Game(String whitePlayer, String blackPlayer, Integer whiteElo, Integer blackElo, String result,
			String date, String event, String site, String termination) {
	}

	@JsonInclude(JsonInclude.Include.NON_EMPTY)
	public record ImportantMoment(int ply, String move, String bestMove, String classification,
			@JsonInclude(JsonInclude.Include.NON_NULL) Double loss,
			@JsonInclude(JsonInclude.Include.NON_NULL) Integer mateBefore,
			@JsonInclude(JsonInclude.Include.NON_NULL) Integer mateAfter,
			@JsonInclude(JsonInclude.Include.NON_NULL) Integer bestMoveMate,
			@JsonInclude(JsonInclude.Include.NON_NULL) Integer playedMoveMate) {

		private static ImportantMoment from(MoveAnalysis move, List<String> moves) {
			int moveIndex = move.plyNumber() - 1;
			if (moveIndex < 0 || moveIndex >= moves.size()
					|| !Objects.equals(moves.get(moveIndex), move.playedMove())) {
				throw new IllegalStateException(
						"Important moment ply does not match the complete move list: " + move.plyNumber());
			}
			return new ImportantMoment(
					move.plyNumber(), move.playedMove(), move.bestMove(), move.classification(),
					move.matchedMoveLoss(), move.mateBefore(), move.mateAfter(),
					move.bestMoveMate(), move.playedMoveMate());
		}
	}
}
