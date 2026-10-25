package com.dakshcontent.chess.agent.dto.response;

import java.util.List;

public record ChessAnalysisResponse(String whitePlayer, String blackPlayer, String result, String date, String event,
		String site, List<MoveAnalysis> moves, List<MoveAnalysis> importantMoments) {
}