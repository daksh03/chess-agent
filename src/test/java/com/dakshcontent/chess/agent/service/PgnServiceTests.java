package com.dakshcontent.chess.agent.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.github.bhlangonijr.chesslib.move.MoveList;

class PgnServiceTests {

	private final PgnService pgnService = new PgnService();

	@Test
	void parsesCommentsAndNestedVariations() {
		String pgn = """
				[White "Alice"]
				[Black "Bob"]
				[Result "1-0"]

				1. e4 {main line comment} e5 (1... c5 (1... e6)) 2. Nf3 ; line comment
				Nc6 1-0
				""";

		MoveList moves = pgnService.parseMoves(pgn);

		assertEquals(4, moves.size());
	}

	@Test
	void startsFromPgnFen() {
		String fen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR b KQkq - 0 1";
		String pgn = """
				[SetUp "1"]
				[FEN "%s"]

				1... e5
				""".formatted(fen);

		MoveList moves = pgnService.parseMoves(pgn);
		List<String> beforeMoves = pgnService.getPositionsBeforeMoves(moves);

		assertEquals(1, moves.size());
		assertTrue(beforeMoves.getFirst().startsWith("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR b"));
	}

	@Test
	void rejectsPgnWithoutMoves() {
		assertThrows(IllegalArgumentException.class, () -> pgnService.parseMoves("[Result \"*\"]"));
	}

	@Test
	void rejectsUnclosedComments() {
		assertThrows(IllegalArgumentException.class,
				() -> pgnService.parseMoves("[White \"Alice\"]\n\n1. e4 {unfinished"));
	}
}
