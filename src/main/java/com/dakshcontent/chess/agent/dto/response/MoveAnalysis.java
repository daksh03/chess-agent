package com.dakshcontent.chess.agent.dto.response;

public record MoveAnalysis(int moveNumber, String playedMove, String bestMove, String fenBefore, String fenAfter,
		double evaluationBefore, double evaluationAfter, double evaluationLoss, String classification) {
}