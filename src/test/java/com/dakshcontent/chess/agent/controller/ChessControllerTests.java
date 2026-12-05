package com.dakshcontent.chess.agent.controller;

import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.dakshcontent.chess.agent.dto.response.ChessAnalysisResponse;
import com.dakshcontent.chess.agent.dto.response.CompactChessAnalysisResponse;
import com.dakshcontent.chess.agent.dto.response.MoveAnalysis;
import com.dakshcontent.chess.agent.service.ChessAnalysisService;
import com.dakshcontent.chess.agent.service.PgnService;

class ChessControllerTests {

	private static final String PGN = """
			[White "Player A"]
			[Black "Player B"]
			[WhiteElo "1500"]
			[BlackElo "1600"]
			[Result "0-1"]
			[Date "2026.09.19"]
			[Event "Live Chess"]
			[Site "Chess.com"]
			[Termination "Normal"]

			1. e4 *
			""";
	private static final String PGN_WITHOUT_OPTIONAL_METADATA = """
			[White "Player A"]
			[Black "Player B"]
			[Result "*"]

			1. e4 *
			""";

	private ChessAnalysisService chessAnalysisService;
	private MockMvc mockMvc;
	private ChessAnalysisResponse analysis;

	@BeforeEach
	void setUp() {
		chessAnalysisService = Mockito.mock(ChessAnalysisService.class);
		mockMvc = MockMvcBuilders.standaloneSetup(new ChessController(chessAnalysisService, new PgnService())).build();
		analysis = analysis();
		when(chessAnalysisService.analyze(PGN)).thenReturn(analysis);
	}

	@Test
	void detailedFormatRetainsTheExistingTextResponseStructure() throws Exception {
		mockMvc.perform(post("/api/chess/analyze")
				.queryParam("detail", "true")
				.contentType(MediaType.TEXT_PLAIN)
				.content(PGN))
				.andExpect(status().isOk())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
				.andExpect(jsonPath("$.whitePlayer").value("Player A"))
				.andExpect(jsonPath("$.moves[0].moveNumber").value(1))
				.andExpect(jsonPath("$.moves[0].plyNumber").value(1))
				.andExpect(jsonPath("$.moves[0].fenBefore").value("before-fen"))
				.andExpect(jsonPath("$.moves[0].fenAfter").value("after-fen"))
				.andExpect(jsonPath("$.moves[0].evaluationBefore").value(0.1))
				.andExpect(jsonPath("$.moves[0].evaluationAfter").value(0.09))
				.andExpect(jsonPath("$.moves[0].evaluationLoss").value(0.01))
				.andExpect(jsonPath("$.moves[0].bestMoveScore").value(0.1))
				.andExpect(jsonPath("$.moves[0].playedMoveScore").value(0.09))
				.andExpect(jsonPath("$.moves[0].positionBeforeStatus").value("ACTIVE"))
				.andExpect(jsonPath("$.moves[1].matchedEvaluationDiagnostic").value("No exact score."))
				.andExpect(jsonPath("$.importantMoments[0].fenBefore").value("before-fen"));

		verify(chessAnalysisService, times(1)).analyze(PGN);
	}

	@Test
	void detailedFormatStillAcceptsTheExistingJsonRequestDto() throws Exception {
		mockMvc.perform(post("/api/chess/analyze")
				.queryParam("detail", "true")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"pgn\":\"" + PGN.replace("\n", "\\n").replace("\"", "\\\"") + "\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.moves[0].fenBefore").value("before-fen"))
				.andExpect(jsonPath("$.moves[0].evaluationBefore").value(0.1));

		verify(chessAnalysisService, times(1)).analyze(PGN);
	}

	@Test
	void compactTextIsTheDefaultWithMoveStringsAndDetailedImportantMoments() throws Exception {
		mockMvc.perform(post("/api/chess/analyze")
				.contentType(MediaType.TEXT_PLAIN)
				.content(PGN))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.game.whitePlayer").value("Player A"))
				.andExpect(jsonPath("$.game.blackPlayer").value("Player B"))
				.andExpect(jsonPath("$.game.whiteElo").value(1500))
				.andExpect(jsonPath("$.game.blackElo").value(1600))
				.andExpect(jsonPath("$.game.result").value("0-1"))
				.andExpect(jsonPath("$.game.date").value("2026.09.19"))
				.andExpect(jsonPath("$.game.event").value("Live Chess"))
				.andExpect(jsonPath("$.game.site").value("Chess.com"))
				.andExpect(jsonPath("$.game.termination").value("Normal"))
				.andExpect(jsonPath("$.totalPlies").value(5))
				.andExpect(jsonPath("$.classificationCounts.GOOD").value(1))
				.andExpect(jsonPath("$.classificationCounts.UNAVAILABLE").value(1))
				.andExpect(jsonPath("$.classificationCounts.MISSED_MATE").value(1))
				.andExpect(jsonPath("$.classificationCounts.INCONCLUSIVE").value(1))
				.andExpect(jsonPath("$.classificationCounts.CHECKMATE").value(1))
				.andExpect(jsonPath("$.moves[0]").value("e2e4"))
				.andExpect(jsonPath("$.moves[1]").value("e7e5"))
				.andExpect(jsonPath("$.moves[2]").value("g1f3"))
				.andExpect(jsonPath("$.moves[3]").value("b8c6"))
				.andExpect(jsonPath("$.moves[4]").value("f3g5"))
				.andExpect(jsonPath("$.importantMoments[0].ply").value(1))
				.andExpect(jsonPath("$.importantMoments[0].move").value("e2e4"))
				.andExpect(jsonPath("$.importantMoments[0].loss").value(0.01))
				.andExpect(jsonPath("$.importantMoments[0].mateBefore").doesNotExist())
				.andExpect(jsonPath("$.importantMoments[1].ply").value(3))
				.andExpect(jsonPath("$.importantMoments[1].move").value("g1f3"))
				.andExpect(jsonPath("$.importantMoments[1].bestMove").value("b1c3"))
				.andExpect(jsonPath("$.importantMoments[1].classification").value("MISSED_MATE"))
				.andExpect(jsonPath("$.importantMoments[1].loss").doesNotExist())
				.andExpect(jsonPath("$.importantMoments[1].mateBefore").value(4))
				.andExpect(jsonPath("$.importantMoments[1].mateAfter").value(-2))
				.andExpect(jsonPath("$.importantMoments[1].bestMoveMate").value(2))
				.andExpect(jsonPath("$.importantMoments[1].playedMoveMate").value(-3))
				.andExpect(jsonPath("$.importantMoments[2].ply").value(5))
				.andExpect(jsonPath("$.importantMoments[2].move").value("f3g5"))
				.andExpect(jsonPath("$.importantMoments[2].classification").value("CHECKMATE"))
				.andExpect(jsonPath("$.importantMoments[2].mateAfter").value(0))
				.andExpect(jsonPath("$.whitePlayer").doesNotExist())
				.andExpect(jsonPath("$.fenBefore").doesNotExist())
				.andExpect(jsonPath("$.evaluationBefore").doesNotExist())
				.andExpect(jsonPath("$.importantMomentPlies").doesNotExist())
				.andReturn();

		verify(chessAnalysisService, times(1)).analyze(PGN);
	}

	@Test
	void classificationCountsIncludeEveryClassificationAndSumToTotalPlies() {
		CompactChessAnalysisResponse compact = CompactChessAnalysisResponse.from(
				analysis, "1500", "1600", "Normal");

		assertThat(compact.classificationCounts().values().stream().mapToInt(Integer::intValue).sum())
				.isEqualTo(compact.totalPlies());
		assertThat(compact.classificationCounts()).containsOnlyKeys(
				"GOOD", "UNAVAILABLE", "MISSED_MATE", "INCONCLUSIVE", "CHECKMATE");
	}

	@Test
	void compactJsonDefaultAcceptsExistingRequestDtoAndMapsOnlyOneAnalysis() throws Exception {
		mockMvc.perform(post("/api/chess/analyze")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"pgn\":\"" + PGN.replace("\n", "\\n").replace("\"", "\\\"") + "\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalPlies").value(5))
				.andExpect(jsonPath("$.moves[1]").value("e7e5"))
				.andExpect(jsonPath("$.importantMoments[0].ply").value(1))
				.andExpect(jsonPath("$.classificationCounts.UNAVAILABLE").value(1));

		verify(chessAnalysisService, times(1)).analyze(PGN);
	}

	@Test
	void compactOmitsUnavailableOptionalGameMetadata() throws Exception {
		when(chessAnalysisService.analyze(PGN_WITHOUT_OPTIONAL_METADATA)).thenReturn(
				new ChessAnalysisResponse("Player A", "Player B", "*", null, null, null,
						analysis.moves(), analysis.importantMoments()));

		mockMvc.perform(post("/api/chess/analyze")
				.contentType(MediaType.TEXT_PLAIN)
				.content(PGN_WITHOUT_OPTIONAL_METADATA))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.game.whitePlayer").value("Player A"))
				.andExpect(jsonPath("$.game.blackPlayer").value("Player B"))
				.andExpect(jsonPath("$.game.result").value("*"))
				.andExpect(jsonPath("$.game.whiteElo").doesNotExist())
				.andExpect(jsonPath("$.game.blackElo").doesNotExist())
				.andExpect(jsonPath("$.game.date").doesNotExist())
				.andExpect(jsonPath("$.game.event").doesNotExist())
				.andExpect(jsonPath("$.game.site").doesNotExist())
				.andExpect(jsonPath("$.game.termination").doesNotExist());

		verify(chessAnalysisService, times(1)).analyze(PGN_WITHOUT_OPTIONAL_METADATA);
	}

	private ChessAnalysisResponse analysis() {
		MoveAnalysis ordinary = new MoveAnalysis(1, "e2e4", "d2d4", "before-fen", "after-fen",
				0.1, 0.09, 0.01, "GOOD", null, null, "ACTIVE", "ACTIVE",
				1, 1, "WHITE", 0.1, null, 0.09, null, 0.01, "AVAILABLE", null);
		MoveAnalysis unavailable = new MoveAnalysis(2, "e7e5", "c7c5", "missing-before", "missing-after",
				0.09, 0.1, 0.01, "UNAVAILABLE", null, null, "ACTIVE", "ACTIVE",
				2, 1, "BLACK", 0.1, null, null, null, null, "UNAVAILABLE", "No exact score.");
		MoveAnalysis mate = new MoveAnalysis(3, "g1f3", "b1c3", "mate-before-fen", "mate-after-fen",
				null, null, null, "MISSED_MATE", 4, -2, "ACTIVE", "ACTIVE",
				3, 2, "WHITE", null, 2, null, -3, null, "MATE_COMPARISON", null);
		MoveAnalysis inconclusive = new MoveAnalysis(4, "b8c6", "g8f6", "inconclusive-before", "inconclusive-after",
				0.1, 0.1, 0.0, "INCONCLUSIVE", null, null, "ACTIVE", "ACTIVE",
				4, 2, "BLACK", 0.1, null, 0.11, null, -0.01, "AVAILABLE", null);
		MoveAnalysis checkmate = new MoveAnalysis(5, "f3g5", "(none)", "check-before", "check-after",
				0.0, null, null, "CHECKMATE", null, 0, "ACTIVE", "CHECKMATE",
				5, 3, "WHITE", null, null, null, null, null, "UNAVAILABLE", null);
		return new ChessAnalysisResponse("Player A", "Player B", "0-1", "2026.09.19",
				"Live Chess", "Chess.com", List.of(ordinary, unavailable, mate, inconclusive, checkmate),
				List.of(ordinary, mate, checkmate));
	}
}
