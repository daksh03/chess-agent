package com.dakshcontent.chess.agent.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.Test;

class StockfishServiceTests {

	private final StockfishService service = new StockfishService("missing-stockfish-binary", 1, 1000);

	@Test
	void retainsCentipawnAndMateScoresAsDifferentTypes() throws IOException {
		ChessEvaluation centipawns = service.extractEvaluation("info depth 18 score cp 492 nodes 10");
		ChessEvaluation mate = service.extractEvaluation("info depth 18 score mate 3 nodes 10");

		assertEquals(492, centipawns.centipawns());
		assertNull(centipawns.mate());
		assertNull(mate.centipawns());
		assertEquals(3, mate.mate());
	}

	@Test
	void rejectsMateZeroFromAnActiveEngineSearch() {
		assertThrows(IOException.class, () -> service.extractEvaluation("info depth 18 score mate 0"));
	}

	@Test
	void identifiesCheckmateWithoutStartingStockfish() {
		String checkmateFen = "7k/6Q1/6K1/8/8/8/8/8 b - - 0 1";

		StockfishService.PositionAnalysis analysis = service.analyzePositions(List.of(checkmateFen)).getFirst();

		assertEquals("(none)", analysis.bestMove());
		assertEquals(ChessEvaluation.PositionStatus.CHECKMATE, analysis.evaluation().status());
		assertTrue(analysis.evaluation().whiteWins());
	}

	@Test
	void identifiesCheckWithLegalMovesWithoutTreatingItAsCheckmate() {
		String checkFen = "4k3/8/8/8/8/8/8/4R1K1 b - - 0 1";

		StockfishService.PositionState state = service.getPositionState(checkFen);

		assertEquals(ChessEvaluation.PositionStatus.CHECK, state.status());
		assertNull(state.terminalAnalysis());
	}

	@Test
	void identifiesStalemateWithoutStartingStockfish() {
		String stalemateFen = "7k/5Q2/6K1/8/8/8/8/8 b - - 0 1";

		StockfishService.PositionAnalysis analysis = service.analyzePositions(List.of(stalemateFen)).getFirst();

		assertEquals("(none)", analysis.bestMove());
		assertEquals(ChessEvaluation.PositionStatus.STALEMATE, analysis.evaluation().status());
		assertEquals(0, analysis.evaluation().centipawns());
	}
}
