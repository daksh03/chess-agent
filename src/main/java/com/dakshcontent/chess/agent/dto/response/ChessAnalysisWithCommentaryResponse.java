package com.dakshcontent.chess.agent.dto.response;

import com.dakshcontent.chess.agent.dto.commentary.CommentaryResponse;

public record ChessAnalysisWithCommentaryResponse(
		CompactChessAnalysisResponse analysis,
		String commentaryStatus,
		CommentaryResponse commentary,
		String commentaryError) {

	private static final String GENERATION_FAILED_MESSAGE =
			"Commentary generation failed. Chess analysis is available.";

	public static ChessAnalysisWithCommentaryResponse success(
			CompactChessAnalysisResponse analysis, CommentaryResponse commentary) {
		return new ChessAnalysisWithCommentaryResponse(analysis, "SUCCESS", commentary, null);
	}

	public static ChessAnalysisWithCommentaryResponse failure(CompactChessAnalysisResponse analysis) {
		return new ChessAnalysisWithCommentaryResponse(
				analysis, "FAILED", null, GENERATION_FAILED_MESSAGE);
	}
}
