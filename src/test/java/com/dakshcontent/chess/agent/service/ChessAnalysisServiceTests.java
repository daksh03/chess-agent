package com.dakshcontent.chess.agent.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.dakshcontent.chess.agent.dto.response.ChessAnalysisResponse;
import com.github.bhlangonijr.chesslib.Board;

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
				return positions.stream().map(fen -> new PositionAnalysis(firstLegalMove(fen),
						ChessEvaluation.centipawns("b".equals(fen.split("\\s+")[1]) ? 100 : -100))).toList();
			}
		};

		ChessAnalysisService service = new ChessAnalysisService(
				pgnService, stockfishService, new MoveEvaluationService(), "Bob");
		ChessAnalysisResponse response = service.analyze(pgn);

		assertEquals(2, analyzedPositions.size());
		assertEquals(-1.0, response.moves().getFirst().evaluationBefore(), 0.001);
		assertEquals(-1.0, response.moves().getFirst().evaluationAfter(), 0.001);
		assertEquals(0.0, response.moves().getFirst().evaluationLoss(), 0.001);
		assertNull(response.moves().getFirst().mateBefore());
		assertEquals("ACTIVE", response.moves().getFirst().positionAfterStatus());
		assertEquals(List.of(), response.importantMoments());
	}

	@Test
	void mateTransitionAtReportedMoveDoesNotBecomeCentipawnLoss() {
		PgnService pgnService = new PgnService();
		String pgn = longKnightGame(43);
		List<String> positionsBefore = pgnService.getPositionsBeforeMoves(pgnService.parseMoves(pgn));
		List<String> positionsAfter = pgnService.getPositions(pgnService.parseMoves(pgn));
		List<String> analyzedPositions = new ArrayList<>();
		StockfishService stockfishService = new StockfishService("stockfish", 1, 1000) {
			@Override
			public List<PositionAnalysis> analyzePositions(List<String> positions) {
				analyzedPositions.addAll(positions);
				return positions.stream().map(fen -> new PositionAnalysis(firstLegalMove(fen),
						fen.equals(positionsBefore.get(42)) ? ChessEvaluation.centipawns(492)
								: fen.equals(positionsAfter.get(42)) ? ChessEvaluation.mate(3)
										: ChessEvaluation.centipawns(0))).toList();
			}
		};

		ChessAnalysisService service = new ChessAnalysisService(
				pgnService, stockfishService, new MoveEvaluationService(), "Alice");
		ChessAnalysisResponse response = service.analyze(pgn);
		var move43 = response.moves().get(42);

		assertEquals(44, analyzedPositions.size());
		assertEquals(4.92, move43.evaluationBefore(), 0.001);
		assertNull(move43.evaluationAfter());
		assertNull(move43.evaluationLoss());
		assertEquals(-3, move43.mateAfter());
		assertEquals("MISSED_MATE_ESCAPE", move43.classification());
	}

	@Test
	void consecutivePositionEvaluationsAreIdenticalAcrossAdjacentMoves() {
		PgnService pgnService = new PgnService();
		String pgn = longKnightGame(46);
		StockfishService stockfishService = new StockfishService("stockfish", 1, 1000) {
			@Override
			public List<PositionAnalysis> analyzePositions(List<String> positions) {
				return positions.stream().map(fen -> {
					String[] fields = fen.split("\\s+");
					int whiteCentipawns = Math.floorMod(fen.hashCode(), 601) - 300;
					int sideToMoveCentipawns = "w".equals(fields[1])
							? whiteCentipawns
							: -whiteCentipawns;
					return new PositionAnalysis(firstLegalMove(fen),
							ChessEvaluation.centipawns(sideToMoveCentipawns));
				}).toList();
			}
		};

		ChessAnalysisService service = new ChessAnalysisService(
				pgnService, stockfishService, new MoveEvaluationService(), "Alice");
		ChessAnalysisResponse response = service.analyze(pgn);

		assertEquals(46, response.moves().size());
		for (int index = 0; index < response.moves().size() - 1; index++) {
			var current = response.moves().get(index);
			var next = response.moves().get(index + 1);
			assertEquals(current.fenAfter(), next.fenBefore());
			assertEquals(current.evaluationAfter(), next.evaluationBefore());
			assertEquals(current.mateAfter(), next.mateBefore());
			assertEquals(current.positionAfterStatus(), next.positionBeforeStatus());
			assertEquals(current.plyNumber() + 1, next.plyNumber());
		}
		for (int plyNumber : List.of(19, 20, 21, 27, 28, 29, 30, 40, 43, 44, 45, 46)) {
			var move = response.moves().get(plyNumber - 1);
			assertEquals(plyNumber, move.moveNumber());
			assertEquals(plyNumber, move.plyNumber());
			assertEquals((plyNumber + 1) / 2, move.fullMoveNumber());
			assertEquals(plyNumber % 2 == 1 ? "WHITE" : "BLACK", move.movingColor());
		}
	}

	@Test
	void evaluatesEachExactFenOnlyOnceAndRejectsAnIllegalEngineBestMove() {
		PgnService pgnService = new PgnService();
		String pgn = longKnightGame(2);
		List<String> analyzedPositions = new ArrayList<>();
		StockfishService stockfishService = new StockfishService("stockfish", 1, 1000) {
			@Override
			public List<PositionAnalysis> analyzePositions(List<String> positions) {
				analyzedPositions.addAll(positions);
				return positions.stream().map(fen -> new PositionAnalysis(firstLegalMove(fen),
						ChessEvaluation.centipawns(0))).toList();
			}
		};
		ChessAnalysisService service = new ChessAnalysisService(
				pgnService, stockfishService, new MoveEvaluationService(), "Alice");

		ChessAnalysisResponse response = service.analyze(pgn);

		assertEquals(3, analyzedPositions.size());
		assertEquals(3, analyzedPositions.stream().distinct().count());
		assertEquals(response.moves().get(0).evaluationAfter(), response.moves().get(1).evaluationBefore());

		StockfishService illegalBestMoveService = new StockfishService("stockfish", 1, 1000) {
			@Override
			public List<PositionAnalysis> analyzePositions(List<String> positions) {
				return positions.stream().map(fen -> new PositionAnalysis("a1a8",
						ChessEvaluation.centipawns(0))).toList();
			}
		};
		ChessAnalysisService invalidService = new ChessAnalysisService(
				pgnService, illegalBestMoveService, new MoveEvaluationService(), "Alice");
		org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () -> invalidService.analyze(pgn));
	}

	private String firstLegalMove(String fen) {
		Board board = new Board();
		board.loadFromFen(fen);
		return board.legalMoves().getFirst().toString();
	}

	private String longKnightGame(int plyCount) {
		String[] moves = {"Nf3", "Nf6", "Ng1", "Ng8"};
		StringBuilder pgn = new StringBuilder("""
				[White "Alice"]
				[Black "Bob"]
				[Result "*"]

				""");
		for (int ply = 0; ply < plyCount; ply++) {
			if (ply % 2 == 0) {
				pgn.append(ply / 2 + 1).append(". ");
			}
			pgn.append(moves[ply % moves.length]).append(' ');
		}
		return pgn.append('*').toString();
	}
}
