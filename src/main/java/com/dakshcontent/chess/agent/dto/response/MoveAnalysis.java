package com.dakshcontent.chess.agent.dto.response;

public record MoveAnalysis(int moveNumber, String playedMove, String bestMove, String fenBefore, String fenAfter,
		Double evaluationBefore, Double evaluationAfter, Double evaluationLoss, String classification,
		Integer mateBefore, Integer mateAfter, String positionBeforeStatus, String positionAfterStatus) {
}