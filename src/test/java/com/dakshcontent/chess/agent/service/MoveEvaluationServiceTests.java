package com.dakshcontent.chess.agent.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.dakshcontent.chess.agent.dto.response.MoveAnalysis;

class MoveEvaluationServiceTests {

	private final MoveEvaluationService service = new MoveEvaluationService();

	@Test
	void keepsWhiteToMoveCentipawnScoreInWhitePerspective() {
		ChessEvaluation evaluation = service.normalizeForWhite(ChessEvaluation.centipawns(125), fen("w"));

		assertEquals(125, evaluation.centipawns());
	}

	@Test
	void flipsBlackToMoveCentipawnScoreToWhitePerspective() {
		ChessEvaluation evaluation = service.normalizeForWhite(ChessEvaluation.centipawns(125), fen("b"));

		assertEquals(-125, evaluation.centipawns());
	}

	@Test
	void flipsBlackToMoveMateScoreToWhitePerspective() {
		ChessEvaluation evaluation = service.normalizeForWhite(ChessEvaluation.mate(3), fen("b"));

		assertEquals(-3, evaluation.mate());
	}

	@Test
	void calculatesWhiteMoveLossFromWhitePerspective() {
		Double loss = service.calculateEvaluationLoss(
				ChessEvaluation.centipawns(150), ChessEvaluation.centipawns(25), true);

		assertEquals(1.25, loss, 0.001);
	}

	@Test
	void calculatesBlackMoveLossFromWhitePerspective() {
		Double loss = service.calculateEvaluationLoss(
				ChessEvaluation.centipawns(150), ChessEvaluation.centipawns(25), false);

		assertEquals(-1.25, loss, 0.001);
	}

	@Test
	void classifiesPositionImprovementsAsGoodForBothColors() {
		assertEquals("GOOD", classify(ChessEvaluation.centipawns(0),
				ChessEvaluation.centipawns(100), true));
		assertEquals("GOOD", classify(ChessEvaluation.centipawns(0),
				ChessEvaluation.centipawns(-100), false));
	}

	@Test
	void classifiesPositionWorseningUsingSameLossRulesForBothColors() {
		assertEquals("INACCURACY", classify(ChessEvaluation.centipawns(100),
				ChessEvaluation.centipawns(50), true));
		assertEquals("MISTAKE", classify(ChessEvaluation.centipawns(-100),
				ChessEvaluation.centipawns(20), false));
		assertEquals("MISTAKE", classify(ChessEvaluation.centipawns(250),
				ChessEvaluation.centipawns(0), true));
		assertEquals("MISTAKE", classify(ChessEvaluation.centipawns(-250),
				ChessEvaluation.centipawns(0), false));
	}

	@Test
	void classifiesLargeAdvantageReversalsAsBlundersForBothColors() {
		assertEquals("BLUNDER", classify(ChessEvaluation.centipawns(200),
				ChessEvaluation.centipawns(-200), true));
		assertEquals("BLUNDER", classify(ChessEvaluation.centipawns(-200),
				ChessEvaluation.centipawns(200), false));
	}

	@Test
	void doesNotCalculateCentipawnLossAcrossMateTransition() {
		assertNull(service.calculateEvaluationLoss(
				ChessEvaluation.centipawns(492), ChessEvaluation.mate(-3), true));
		assertEquals("BLUNDER", service.classify(ChessEvaluation.centipawns(492),
				ChessEvaluation.mate(-3), true, null, "g1f3", "d2d4"));
	}

	@Test
	void recognizesForcedMateAndCheckmateSeparately() {
		assertEquals("FORCED_MATE", service.classify(ChessEvaluation.centipawns(0),
				ChessEvaluation.mate(4), true, null, "f7f8", "a2a3"));
		assertEquals("CHECKMATE", service.classify(ChessEvaluation.centipawns(300),
				ChessEvaluation.checkmate(true), true, null, "g6g7", "a2a3"));
		assertEquals("BLUNDER", service.classify(ChessEvaluation.centipawns(300),
				ChessEvaluation.checkmate(false), true, null, "g6g7", "a2a3"));
	}

	@Test
	void detectsGivingUpMateAndEscapingOpponentMate() {
		assertEquals("BLUNDER", service.classify(ChessEvaluation.mate(5),
				ChessEvaluation.centipawns(100), true, null, "a2a3", "b2b3"));
		assertEquals("GOOD", service.classify(ChessEvaluation.mate(-5),
				ChessEvaluation.centipawns(-100), true, null, "a2a3", "b2b3"));
		assertEquals("MISTAKE", service.classify(ChessEvaluation.mate(-5),
				ChessEvaluation.mate(-2), true, null, "a2a3", "b2b3"));
		assertEquals("MISTAKE", service.classify(ChessEvaluation.mate(2),
				ChessEvaluation.mate(5), true, null, "a2a3", "b2b3"));
	}

	@Test
	void handlesStalemateAsDrawWithoutMateArithmetic() {
		ChessEvaluation stalemate = ChessEvaluation.stalemate();

		assertEquals(0, stalemate.centipawns());
		assertEquals("MISTAKE", classify(ChessEvaluation.centipawns(150), stalemate, true));
		assertEquals("GOOD", classify(ChessEvaluation.centipawns(-150), stalemate, true));
	}

	@Test
	void selectsPlayerMomentsBySeverityAndGroupsConsecutiveTacticalErrors() {
		List<MoveAnalysis> moments = service.selectImportantMoments(List.of(
				move(19, "MISTAKE", 1.2, "w"),
				move(20, "BLUNDER", 3.0, "b"),
				move(21, "BLUNDER", 2.5, "w"),
				move(30, "INACCURACY", 0.6, "w"),
				move(32, "BRILLIANT", -0.1, "w"),
				move(40, "FORCED_MATE", null, "w"),
				move(43, "BLUNDER", null, "w"),
				move(44, "CHECKMATE", null, "b"),
				move(45, "MISTAKE", 1.4, "w"),
				move(46, "BLUNDER", 2.2, "b")), true);

		assertEquals(List.of(21, 30, 32, 40, 43), moments.stream().map(MoveAnalysis::moveNumber).toList());
	}

	private String classify(ChessEvaluation before, ChessEvaluation after, boolean whiteMoved) {
		Double loss = service.calculateEvaluationLoss(before, after, whiteMoved);
		return service.classify(before, after, whiteMoved, loss, "a2a3", "b2b3");
	}

	private MoveAnalysis move(int number, String classification, Double loss, String sideToMove) {
		String fenBefore = "8/8/8/8/8/8/8/8 " + sideToMove + " - - 0 1";
		return new MoveAnalysis(number, "a2a3", "b2b3", fenBefore, fenBefore,
				0.0, 0.0, loss, classification, null, null, "ACTIVE", "ACTIVE");
	}

	private String fen(String sideToMove) {
		return "8/8/8/8/8/8/8/8 " + sideToMove + " - - 0 1";
	}
}
