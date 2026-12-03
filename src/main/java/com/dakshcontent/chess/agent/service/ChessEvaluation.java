package com.dakshcontent.chess.agent.service;

public record ChessEvaluation(Integer centipawns, Integer mate, PositionStatus status, Boolean whiteWins) {

	public ChessEvaluation {
		if (status == null) {
			throw new IllegalArgumentException("Evaluation status must be provided");
		}
		if (centipawns != null && mate != null) {
			throw new IllegalArgumentException("Evaluation cannot be both centipawns and mate");
		}
		if ((status == PositionStatus.ACTIVE || status == PositionStatus.CHECK)
				&& ((centipawns == null) == (mate == null) || Integer.valueOf(0).equals(mate))) {
			throw new IllegalArgumentException("Non-terminal evaluation must contain centipawns or a non-zero mate score");
		}
		if (status == PositionStatus.CHECKMATE && whiteWins == null) {
			throw new IllegalArgumentException("Checkmate evaluation must identify the winner");
		}
		if (status != PositionStatus.CHECKMATE && whiteWins != null) {
			throw new IllegalArgumentException("Only a checkmate evaluation has a winner");
		}
		if (status == PositionStatus.CHECKMATE
				&& (centipawns != null || !Integer.valueOf(0).equals(mate))) {
			throw new IllegalArgumentException("Checkmate evaluation must have mate distance zero");
		}
		if (status == PositionStatus.STALEMATE
				&& (!Integer.valueOf(0).equals(centipawns) || mate != null)) {
			throw new IllegalArgumentException("Stalemate evaluation must have a zero centipawn score");
		}
	}

	public static ChessEvaluation centipawns(int centipawns) {
		return new ChessEvaluation(centipawns, null, PositionStatus.ACTIVE, null);
	}

	public static ChessEvaluation mate(int mate) {
		return new ChessEvaluation(null, mate, PositionStatus.ACTIVE, null);
	}

	public static ChessEvaluation checkmate(boolean whiteWins) {
		return new ChessEvaluation(null, 0, PositionStatus.CHECKMATE, whiteWins);
	}

	public static ChessEvaluation stalemate() {
		return new ChessEvaluation(0, null, PositionStatus.STALEMATE, null);
	}

	public ChessEvaluation fromSideToWhitePerspective(boolean whiteToMove) {
		if (status == PositionStatus.CHECKMATE || status == PositionStatus.STALEMATE || whiteToMove) {
			return this;
		}
		return new ChessEvaluation(centipawns == null ? null : -centipawns,
				mate == null ? null : -mate, status, whiteWins);
	}

	public ChessEvaluation withPositionStatus(PositionStatus positionStatus) {
		return new ChessEvaluation(centipawns, mate, positionStatus, whiteWins);
	}

	public boolean isMate() {
		return mate != null;
	}

	public boolean isCheckmate() {
		return status == PositionStatus.CHECKMATE;
	}

	public boolean isStalemate() {
		return status == PositionStatus.STALEMATE;
	}

	public boolean isCheck() {
		return status == PositionStatus.CHECK;
	}

	public boolean mateWinnerIsWhite() {
		if (isCheckmate()) {
			return Boolean.TRUE.equals(whiteWins);
		}
		if (mate == null || mate == 0) {
			throw new IllegalStateException("Evaluation does not identify a mate winner");
		}
		return mate > 0;
	}

	public Double evaluationInPawns() {
		return centipawns == null ? null : centipawns / 100.0;
	}

	public enum PositionStatus {
		ACTIVE,
		CHECK,
		CHECKMATE,
		STALEMATE
	}
}
