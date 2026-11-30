package com.dakshcontent.chess.agent.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.dakshcontent.chess.agent.dto.response.ChessAnalysisResponse;

class ChessAnalysisServiceTests {

	@Test
	void convertsEvaluationsUsingSideToMoveFromStartingFen() {
		PgnService pgnService = new PgnService();
		String pgn = """
				[White "Alice"]
				[Black "Bob"]
				[SetUp "1"]
				[FEN "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR b KQkq - 0 1"]
				[Result "*"]

				1... e5 *
				""";
		List<String> analyzedPositions = new ArrayList<>();
		StockfishService stockfishService = new StockfishService("stockfish", 1, 1000) {
			@Override
			public List<PositionAnalysis> analyzePositions(List<String> positions) {
				analyzedPositions.addAll(positions);
				return List.of(new PositionAnalysis("e7e5", 100), new PositionAnalysis("e7e5", -100));
			}
		};

		ChessAnalysisService service = new ChessAnalysisService(pgnService, stockfishService, "Bob");
		ChessAnalysisResponse response = service.analyze(pgn);

		assertEquals(2, analyzedPositions.size());
		assertEquals(1.0, response.moves().getFirst().evaluationBefore(), 0.001);
		assertEquals(1.0, response.moves().getFirst().evaluationAfter(), 0.001);
		assertEquals(0.0, response.moves().getFirst().evaluationLoss(), 0.001);
		assertEquals(List.of(), response.importantMoments());
	}
}
