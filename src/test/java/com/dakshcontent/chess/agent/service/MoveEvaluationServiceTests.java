package com.dakshcontent.chess.agent.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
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
	void equalWhiteAdvantageFromEitherSideToMoveNormalizesToTheSameScore() {
		ChessEvaluation whiteToMove = service.normalizeForWhite(ChessEvaluation.centipawns(125), fen("w"));
		ChessEvaluation blackToMove = service.normalizeForWhite(ChessEvaluation.centipawns(-125), fen("b"));

		assertEquals(whiteToMove.centipawns(), blackToMove.centipawns());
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
	void calculatesMatchedMoveLossFromTheMovingPlayersPerspective() {
		assertEquals(1.5, service.calculateMatchedMoveLoss(
				ChessEvaluation.centipawns(200), ChessEvaluation.centipawns(50), true), 0.001);
		assertEquals(1.5, service.calculateMatchedMoveLoss(
				ChessEvaluation.centipawns(-200), ChessEvaluation.centipawns(-50), false), 0.001);
		assertEquals(-0.5, service.calculateMatchedMoveLoss(
				ChessEvaluation.centipawns(0), ChessEvaluation.centipawns(50), true), 0.001);
		assertEquals(0.05, service.calculateMatchedMoveLoss(
				ChessEvaluation.centipawns(0), ChessEvaluation.centipawns(-5), true), 0.001);
		assertEquals(-0.09, service.calculateMatchedMoveLoss(
				ChessEvaluation.centipawns(0), ChessEvaluation.centipawns(9), true), 0.001);
		assertEquals(-0.10, service.calculateMatchedMoveLoss(
				ChessEvaluation.centipawns(0), ChessEvaluation.centipawns(10), true), 0.001);
		assertEquals(-0.11, service.calculateMatchedMoveLoss(
				ChessEvaluation.centipawns(0), ChessEvaluation.centipawns(11), true), 0.001);
		assertNull(service.calculateMatchedMoveLoss(
				ChessEvaluation.mate(3), ChessEvaluation.centipawns(50), true));
	}

	@Test
	void convertsRawBlackToMoveScoresToWhitePerspectiveBeforeMatchedComparison() {
		ChessEvaluation bestRaw = ChessEvaluation.centipawns(200);
		ChessEvaluation playedRaw = ChessEvaluation.centipawns(50);
		ChessEvaluation bestWhite = service.normalizeForWhite(bestRaw, fen("b"));
		ChessEvaluation playedWhite = service.normalizeForWhite(playedRaw, fen("b"));

		assertEquals(-200, bestWhite.centipawns());
		assertEquals(-50, playedWhite.centipawns());
		assertEquals(1.5, service.calculateMatchedMoveLoss(bestWhite, playedWhite, false), 0.001);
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
		assertEquals("BLUNDER", classify(ChessEvaluation.centipawns(250),
				ChessEvaluation.centipawns(0), true));
		assertEquals("BLUNDER", classify(ChessEvaluation.centipawns(-250),
				ChessEvaluation.centipawns(0), false));
	}

	@Test
	void appliesLossThresholdsConsistentlyForWhiteAndBlackWithoutRounding() {
		assertEquals("GOOD", classifyWithLoss(true, 29));
		assertEquals("INACCURACY", classifyWithLoss(true, 30));
		assertEquals("INACCURACY", classifyWithLoss(false, 99));
		assertEquals("MISTAKE", classifyWithLoss(false, 100));
		assertEquals("MISTAKE", classifyWithLoss(true, 199));
		assertEquals("BLUNDER", classifyWithLoss(false, 200));
	}

	@Test
	void classifiesLargeAdvantageReversalsAsBlundersForBothColors() {
		assertEquals("BLUNDER", classify(ChessEvaluation.centipawns(200),
				ChessEvaluation.centipawns(-200), true));
		assertEquals("BLUNDER", classify(ChessEvaluation.centipawns(-200),
				ChessEvaluation.centipawns(200), false));
	}

	@Test
	void labelsLargeLossAsMistakeUnlessItChangesTheMoverToALosingPosition() {
		assertEquals("MISTAKE", classify(ChessEvaluation.centipawns(1000),
				ChessEvaluation.centipawns(700), true));
		assertEquals("MISTAKE", classify(ChessEvaluation.centipawns(-1000),
				ChessEvaluation.centipawns(-700), false));
		assertEquals("MISTAKE", classify(ChessEvaluation.centipawns(-500),
				ChessEvaluation.centipawns(-800), true));
		assertEquals("MISTAKE", classify(ChessEvaluation.centipawns(500),
				ChessEvaluation.centipawns(800), false));
		assertEquals("BLUNDER", classify(ChessEvaluation.centipawns(1000),
				ChessEvaluation.centipawns(-250), true));
		assertEquals("BLUNDER", classify(ChessEvaluation.centipawns(-1000),
				ChessEvaluation.centipawns(250), false));
	}

	@Test
	void appliesContextualBlunderRuleSymmetricallyToReportedLargeLossExamples() {
		assertEquals("BLUNDER", classify(ChessEvaluation.centipawns(185),
				ChessEvaluation.centipawns(-407), true));
		assertEquals("BLUNDER", classify(ChessEvaluation.centipawns(-407),
				ChessEvaluation.centipawns(111), false));
		assertEquals("BLUNDER", classify(ChessEvaluation.centipawns(95),
				ChessEvaluation.centipawns(-270), true));
		assertEquals("BLUNDER", classify(ChessEvaluation.centipawns(-490),
				ChessEvaluation.centipawns(218), false));
		assertEquals("BLUNDER", classify(ChessEvaluation.centipawns(83),
				ChessEvaluation.centipawns(442), false));
	}

	@Test
	void regressionExamplesUseMoverPerspectiveAndGameContext() {
		assertEquals("BLUNDER", classify(ChessEvaluation.centipawns(185),
				ChessEvaluation.centipawns(-407), true)); // 19 White, 5.92 loss
		assertEquals("BLUNDER", classify(ChessEvaluation.centipawns(-407),
				ChessEvaluation.centipawns(95), false)); // 20 Black, 5.02 loss
		assertEquals("BLUNDER", classify(ChessEvaluation.centipawns(95),
				ChessEvaluation.centipawns(-255), true)); // 21 White, 3.50 loss
		assertEquals("MISTAKE", classify(ChessEvaluation.centipawns(-243),
				ChessEvaluation.centipawns(-693), true)); // 27 White, already lost
		assertEquals("MISTAKE", classify(ChessEvaluation.centipawns(-693),
				ChessEvaluation.centipawns(-244), false)); // 28 Black, still winning
		assertEquals("BLUNDER", classify(ChessEvaluation.centipawns(-490),
				ChessEvaluation.centipawns(222), false)); // 30 Black, throws away win
		assertEquals("BLUNDER", classify(ChessEvaluation.centipawns(83),
				ChessEvaluation.centipawns(458), false)); // 40 Black, falls into lost position
	}

	@Test
	void classifiesMatchedMoveLossWithExistingContextualPolicy() {
		assertEquals("INACCURACY", classifyMatched(
				ChessEvaluation.centipawns(0), ChessEvaluation.centipawns(-30), true));
		assertEquals("INACCURACY", classifyMatched(
				ChessEvaluation.centipawns(0), ChessEvaluation.centipawns(30), false));
		assertEquals("BLUNDER", classifyMatched(
				ChessEvaluation.centipawns(200), ChessEvaluation.centipawns(-200), true));
		assertEquals("BLUNDER", classifyMatched(
				ChessEvaluation.centipawns(-200), ChessEvaluation.centipawns(200), false));
		assertEquals("MISTAKE", classifyMatched(
				ChessEvaluation.centipawns(-300), ChessEvaluation.centipawns(-600), true));
		assertEquals("BLUNDER", classifyMatched(
				ChessEvaluation.centipawns(0), ChessEvaluation.centipawns(-250), true));
		assertEquals("UNAVAILABLE", service.classifyMatched(
				ChessEvaluation.centipawns(0), ChessEvaluation.centipawns(0),
				ChessEvaluation.centipawns(0), null, true, StockfishService.MatchedStatus.UNAVAILABLE,
				null, "e2e4", "d2d4"));
		assertEquals("UNAVAILABLE", service.classifyMatched(
				ChessEvaluation.centipawns(0), ChessEvaluation.centipawns(0),
				ChessEvaluation.centipawns(0), ChessEvaluation.centipawns(0), true,
				StockfishService.MatchedStatus.UNAVAILABLE, 0.0, "e2e4", "d2d4"));
		assertEquals("UNAVAILABLE", service.classifyMatched(
				ChessEvaluation.centipawns(0), ChessEvaluation.centipawns(0),
				ChessEvaluation.centipawns(0), null, true,
				StockfishService.MatchedStatus.AVAILABLE, null, "e2e4", "d2d4"));
	}

	@Test
	void treatsNegativeMatchedLossAsInconclusiveRatherThanGuaranteedGood() {
		assertEquals("INCONCLUSIVE", classifyMatched(
				ChessEvaluation.centipawns(0), ChessEvaluation.centipawns(9), true));
		assertEquals("INCONCLUSIVE", classifyMatched(
				ChessEvaluation.centipawns(0), ChessEvaluation.centipawns(10), true));
		assertEquals("INCONCLUSIVE", classifyMatched(
				ChessEvaluation.centipawns(0), ChessEvaluation.centipawns(11), true));
		assertEquals("GOOD", classifyMatched(
				ChessEvaluation.centipawns(0), ChessEvaluation.centipawns(-9), true));
		assertEquals("GOOD", classifyMatched(
				ChessEvaluation.centipawns(0), ChessEvaluation.centipawns(-10), true));
		assertEquals("GOOD", classifyMatched(
				ChessEvaluation.centipawns(0), ChessEvaluation.centipawns(-11), true));
	}

	@Test
	void handlesMatchedMateScoresSeparatelyFromCentipawnThresholds() {
		assertEquals("MISSED_MATE", service.classifyMatched(
				ChessEvaluation.centipawns(0), ChessEvaluation.centipawns(0),
				ChessEvaluation.mate(3), ChessEvaluation.centipawns(100),
				true, StockfishService.MatchedStatus.MATE_COMPARISON, null, "e2e4", "d2d4"));
		assertEquals("MISTAKE", service.classifyMatched(
				ChessEvaluation.centipawns(0), ChessEvaluation.centipawns(0),
				ChessEvaluation.mate(3), ChessEvaluation.mate(5),
				true, StockfishService.MatchedStatus.MATE_COMPARISON, null, "e2e4", "d2d4"));
		assertEquals("FORCED_MATE", service.classifyMatched(
				ChessEvaluation.centipawns(0), ChessEvaluation.centipawns(0),
				ChessEvaluation.centipawns(0), ChessEvaluation.mate(3),
				true, StockfishService.MatchedStatus.MATE_COMPARISON, null, "e2e4", "d2d4"));
	}

	@Test
	void usesConfigurableThresholdsAndRejectsAnUnorderedPolicy() {
		MoveEvaluationService customThresholds = new MoveEvaluationService(
				0.2, 0.4, 1.2, 2.2, -2.5, 1.8, 0.6);
		assertEquals("INACCURACY", customThresholds.classify(
				ChessEvaluation.centipawns(0), ChessEvaluation.centipawns(-25), true, 0.25, "a2a3", "b2b3"));
		org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
				() -> new MoveEvaluationService(0.5, 0.4, 1.0, 2.0, -2.0, 1.5, 0.5));
		org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
				() -> new MoveEvaluationService(Double.NaN, 0.5, 1.0, 2.0, -2.0, 1.5, 0.5));
		MoveEvaluationService customTolerance = new MoveEvaluationService(
				0.2, 0.4, 1.2, 2.2, -2.5, 1.8, 0.6, 0.15);
		assertEquals("GOOD", customTolerance.classifyMatched(
				ChessEvaluation.centipawns(0), ChessEvaluation.centipawns(0),
				ChessEvaluation.centipawns(0), ChessEvaluation.centipawns(-15),
				true, StockfishService.MatchedStatus.AVAILABLE, 0.15, "e2e4", "d2d4"));
		org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
				() -> new MoveEvaluationService(0.2, 0.4, 1.2, 2.2, -2.5, 1.8, 0.6, 0.2));
	}

	@Test
	void doesNotCalculateCentipawnLossAcrossMateTransition() {
		assertNull(service.calculateEvaluationLoss(
				ChessEvaluation.centipawns(492), ChessEvaluation.mate(-3), true));
		assertEquals("MISSED_MATE_ESCAPE", service.classify(ChessEvaluation.centipawns(492),
				ChessEvaluation.mate(-3), true, null, "g1f3", "d2d4"));
	}

	@Test
	void recognizesForcedMateAndCheckmateSeparately() {
		assertEquals("FORCED_MATE", service.classify(ChessEvaluation.centipawns(0),
				ChessEvaluation.mate(4), true, null, "f7f8", "a2a3"));
		assertEquals("MISSED_MATE_ESCAPE", service.classify(ChessEvaluation.centipawns(0),
				ChessEvaluation.mate(-4), true, null, "f7f8", "a2a3"));
		assertEquals("MISTAKE", service.classify(ChessEvaluation.mate(-2),
				ChessEvaluation.mate(-5), false, null, "a2a3", "a2a4"));
		assertEquals("CHECKMATE", service.classify(ChessEvaluation.centipawns(300),
				ChessEvaluation.checkmate(true), true, null, "g6g7", "a2a3"));
		assertEquals("CHECKMATE", service.classify(ChessEvaluation.centipawns(300),
				ChessEvaluation.checkmate(false), true, null, "g6g7", "a2a3"));
	}

	@Test
	void detectsGivingUpMateAndEscapingOpponentMate() {
		assertEquals("BLUNDER", service.classify(ChessEvaluation.mate(5),
				ChessEvaluation.centipawns(100), true, null, "a2a3", "b2b3"));
		assertEquals("GOOD", service.classify(ChessEvaluation.mate(-5),
				ChessEvaluation.centipawns(-100), true, null, "a2a3", "b2b3"));
		assertEquals("FORCED_MATE", service.classify(ChessEvaluation.mate(-5),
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
	void selectsBothPlayersMomentsWithoutDroppingDistinctMovesOrDuplicates() {
		MoveAnalysis move20 = move(20, "BLUNDER", 3.0, "b");
		MoveAnalysis turningPoint = new MoveAnalysis(28, "Qh7+", "Qh7+",
				"4k3/8/8/8/8/8/8/4K3 w - - 0 14", "4k3/8/8/8/8/8/8/4K3 b - - 1 14",
				-2.0, 2.0, -4.0, "GOOD", null, null, "ACTIVE", "CHECK");
		List<MoveAnalysis> fullAnalysis = List.of(
				move(19, "MISTAKE", 1.2, "w"),
				move20,
				move(21, "BLUNDER", 2.5, "w"),
				turningPoint,
				move(30, "INACCURACY", 0.6, "w"),
				move(32, "BRILLIANT", -0.1, "w"),
				move(40, "FORCED_MATE", null, "w"),
				move(43, "BLUNDER", null, "w"),
				move(44, "CHECKMATE", null, "b"),
				move(45, "MISTAKE", 1.4, "w"),
				move(46, "BLUNDER", 2.2, "b"),
				move20);
		List<MoveAnalysis> moments = service.selectImportantMoments(fullAnalysis);

		assertEquals(List.of(19, 20, 21, 28, 30, 32, 40, 43, 44, 45, 46),
				moments.stream().map(MoveAnalysis::moveNumber).toList());
		for (MoveAnalysis moment : moments) {
			MoveAnalysis correspondingMove = fullAnalysis.stream()
					.filter(move -> move.moveNumber() == moment.moveNumber()
							&& move.playedMove().equals(moment.playedMove()))
					.findFirst()
					.orElseThrow();
			assertSame(correspondingMove, moment);
		}
	}

	@Test
	void includesReportedPly29MistakeBetweenAdjacentBlunders() {
		List<MoveAnalysis> analyzedMoves = List.of(
				move(26, "BLUNDER", 2.53, "b"),
				move(27, "BLUNDER", 4.50, "w"),
				move(28, "BLUNDER", 4.49, "b"),
				move(29, "MISTAKE", 2.46, "w"),
				move(30, "BLUNDER", 7.12, "b"));

		List<MoveAnalysis> moments = service.selectImportantMoments(analyzedMoves);

		assertEquals(List.of(26, 27, 28, 29, 30),
				moments.stream().map(MoveAnalysis::plyNumber).toList());
		assertEquals("MISTAKE", moments.get(3).classification());
		assertEquals(2.46, moments.get(3).evaluationLoss());
	}

	@Test
	void importantMomentPolicyUsesMatchedLossAndKeepsMateMomentsAndChronologicalOrder() {
		MoveAnalysis belowConfiguredThreshold = moveWithMatchedLoss(25, "MISTAKE", 3.0, 0.5, "w");
		MoveAnalysis reportedPly29 = moveWithMatchedLoss(29, "MISTAKE", 0.2, 2.46, "w");
		MoveAnalysis nullLossMate = moveWithMatchedLoss(30, "FORCED_MATE", null, null, "b");
		List<MoveAnalysis> moments = service.selectImportantMoments(List.of(
				nullLossMate,
				reportedPly29,
				belowConfiguredThreshold,
				reportedPly29));

		assertEquals(List.of(29, 30), moments.stream().map(MoveAnalysis::plyNumber).toList());
		assertSame(reportedPly29, moments.getFirst());
		assertSame(nullLossMate, moments.get(1));
	}

	@Test
	void includesReportedPly29WhenMatchedLossIs286() {
		String fen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 15";
		MoveAnalysis ply29 = new MoveAnalysis(29, "f3d2", "c1b2", fen, fen,
				-2.44, -4.90, 2.46, "MISTAKE", null, null, "ACTIVE", "ACTIVE",
				29, 15, "WHITE", -2.44, null, -5.30, null, 2.86, "AVAILABLE", null);

		List<MoveAnalysis> moments = service.selectImportantMoments(List.of(ply29));

		assertEquals(List.of(29), moments.stream().map(MoveAnalysis::plyNumber).toList());
		assertEquals("f3d2", moments.getFirst().playedMove());
		assertEquals(2.86, moments.getFirst().matchedMoveLoss());
	}

	@Test
	void doesNotUseGraphLossAsMatchedLossWhenMatchedAnalysisIsUnavailable() {
		String fen = "8/8/8/8/8/8/8/8 w - - 0 1";
		MoveAnalysis unavailableInaccuracy = new MoveAnalysis(12, "a2a3", "b2b3", fen, fen,
				0.0, -4.0, 4.0, "INACCURACY", null, null, "ACTIVE", "ACTIVE",
				12, 6, "WHITE", null, null, null, null, null, "UNAVAILABLE", "timeout");

		assertEquals(List.of(), service.selectImportantMoments(List.of(unavailableInaccuracy)));
	}

	@Test
	void importantMomentInaccuracyThresholdIsConfigurable() {
		MoveEvaluationService customThresholds = new MoveEvaluationService(
				0.2, 0.4, 1.2, 2.2, -2.5, 1.8, 0.6);
		List<MoveAnalysis> moments = customThresholds.selectImportantMoments(List.of(
				moveWithMatchedLoss(8, "INACCURACY", 0.6, 0.39, "w"),
				moveWithMatchedLoss(9, "INACCURACY", 0.1, 0.40, "b")));

		assertEquals(List.of(9), moments.stream().map(MoveAnalysis::plyNumber).toList());
	}

	@Test
	void importantMomentsAreChronologicalAndDeduplicatedByPly() {
		MoveAnalysis ply29 = move(29, "MISTAKE", 2.46, "w");
		List<MoveAnalysis> input = List.of(
				move(30, "BLUNDER", 7.12, "b"),
				ply29,
				move(26, "BLUNDER", 2.53, "b"),
				ply29);

		List<MoveAnalysis> moments = service.selectImportantMoments(input);

		assertEquals(List.of(26, 29, 30), moments.stream().map(MoveAnalysis::plyNumber).toList());
		assertSame(ply29, moments.get(1));
	}

	private String classify(ChessEvaluation before, ChessEvaluation after, boolean whiteMoved) {
		Double loss = service.calculateEvaluationLoss(before, after, whiteMoved);
		return service.classify(before, after, whiteMoved, loss, "a2a3", "b2b3");
	}

	private String classifyWithLoss(boolean whiteMoved, int lossCentipawns) {
		ChessEvaluation before = ChessEvaluation.centipawns(0);
		ChessEvaluation after = ChessEvaluation.centipawns(whiteMoved ? -lossCentipawns : lossCentipawns);
		Double loss = service.calculateEvaluationLoss(before, after, whiteMoved);
		return service.classify(before, after, whiteMoved, loss, "a2a3", "b2b3");
	}

	private String classifyMatched(ChessEvaluation bestMoveScore, ChessEvaluation playedMoveScore,
			boolean whiteMoved) {
		Double loss = service.calculateMatchedMoveLoss(bestMoveScore, playedMoveScore, whiteMoved);
		return service.classifyMatched(ChessEvaluation.centipawns(0), ChessEvaluation.centipawns(0),
				bestMoveScore, playedMoveScore, whiteMoved, StockfishService.MatchedStatus.AVAILABLE,
				loss, "a2a3", "b2b3");
	}

	private MoveAnalysis moveWithMatchedLoss(
			int plyNumber, String classification, Double graphLoss, Double matchedLoss, String sideToMove) {
		String fen = "8/8/8/8/8/8/8/8 " + sideToMove + " - - 0 1";
		return new MoveAnalysis(plyNumber, "a2a3", "b2b3", fen, fen,
				0.0, 0.0, graphLoss, classification, null, null, "ACTIVE", "ACTIVE",
				plyNumber, 1, "w".equals(sideToMove) ? "WHITE" : "BLACK",
				0.0, null, 0.0, null, matchedLoss, "AVAILABLE", null);
	}

	private MoveAnalysis move(int number, String classification, Double loss, String sideToMove) {
		String fenBefore = "8/8/8/8/8/8/8/8 " + sideToMove + " - - 0 1";
		return new MoveAnalysis(number, "a2a3", "b2b3", fenBefore, fenBefore,
				0.0, 0.0, loss, classification, null, null, "ACTIVE", "ACTIVE",
				number, 1, "w".equals(sideToMove) ? "WHITE" : "BLACK",
				0.0, null, 0.0, null, loss, "AVAILABLE", null);
	}

	private String fen(String sideToMove) {
		return "8/8/8/8/8/8/8/8 " + sideToMove + " - - 0 1";
	}
}
