package com.dakshcontent.chess.agent.dto.response;

public record MoveAnalysis(int moveNumber, String playedMove, String bestMove, String fenBefore, String fenAfter,
		Double evaluationBefore, Double evaluationAfter, Double evaluationLoss, String classification,
		Integer mateBefore, Integer mateAfter, String positionBeforeStatus, String positionAfterStatus,
		int plyNumber, int fullMoveNumber, String movingColor) {

	public MoveAnalysis(int moveNumber, String playedMove, String bestMove, String fenBefore, String fenAfter,
			Double evaluationBefore, Double evaluationAfter, Double evaluationLoss, String classification,
			Integer mateBefore, Integer mateAfter, String positionBeforeStatus, String positionAfterStatus) {
		this(moveNumber, playedMove, bestMove, fenBefore, fenAfter, evaluationBefore, evaluationAfter,
				evaluationLoss, classification, mateBefore, mateAfter, positionBeforeStatus, positionAfterStatus,
				moveNumber, fullMoveNumberFromFen(fenBefore), movingColorFromFen(fenBefore));
	}

	private static int fullMoveNumberFromFen(String fen) {
		String[] fields = fen.split("\\s+");
		if (fields.length < 6) {
			throw new IllegalArgumentException("FEN must include a full-move number");
		}
		return Integer.parseInt(fields[5]);
	}

	private static String movingColorFromFen(String fen) {
		String[] fields = fen.split("\\s+");
		if (fields.length < 2) {
			throw new IllegalArgumentException("FEN must include a side to move");
		}
		return switch (fields[1]) {
			case "w" -> "WHITE";
			case "b" -> "BLACK";
			default -> throw new IllegalArgumentException("Invalid FEN side-to-move field");
		};
	}
}
