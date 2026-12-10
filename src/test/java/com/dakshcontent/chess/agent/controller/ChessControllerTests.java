package com.dakshcontent.chess.agent.controller;

import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.hamcrest.Matchers.hasSize;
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

import com.dakshcontent.chess.agent.dto.commentary.CommentaryResponse;
import com.dakshcontent.chess.agent.dto.response.ChessAnalysisResponse;
import com.dakshcontent.chess.agent.dto.response.MoveAnalysis;
import com.dakshcontent.chess.agent.service.ChessAnalysisService;
import com.dakshcontent.chess.agent.service.commentary.CommentaryService;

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
	private ChessAnalysisService chessAnalysisService;
	private CommentaryService commentaryService;
	private MockMvc mockMvc;
	private ChessAnalysisResponse analysis;

	@BeforeEach
	void setUp() {
		chessAnalysisService = Mockito.mock(ChessAnalysisService.class);
		commentaryService = Mockito.mock(CommentaryService.class);
		when(commentaryService.generate(Mockito.any())).thenReturn(
				new CommentaryResponse("Intro", List.of(), "Outro"));
		mockMvc = MockMvcBuilders.standaloneSetup(
				new ChessController(chessAnalysisService, commentaryService)).build();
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
	void compactTextResponseContainsOnlySelectedMoments() throws Exception {
		mockMvc.perform(post("/api/chess/analyze")
				.contentType(MediaType.TEXT_PLAIN)
				.content(PGN))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.*", hasSize(4)))
				.andExpect(jsonPath("$.analysis.pgn").value(PGN))
				.andExpect(jsonPath("$.analysis.importantMoments[0].ply").value(1))
				.andExpect(jsonPath("$.analysis.importantMoments[0].playedMove").doesNotExist())
				.andExpect(jsonPath("$.analysis.importantMoments[0].bestMove").doesNotExist())
				.andExpect(jsonPath("$.analysis.importantMoments[0].classification").value("GOOD"))
				.andExpect(jsonPath("$.analysis.importantMoments[0].loss").value(0.01))
				.andExpect(jsonPath("$.analysis.importantMoments[0].mateBefore").doesNotExist())
				.andExpect(jsonPath("$.analysis.importantMoments[1].ply").value(2))
				.andExpect(jsonPath("$.analysis.importantMoments[1].playedMove").doesNotExist())
				.andExpect(jsonPath("$.analysis.importantMoments[1].classification").value("UNAVAILABLE"))
				.andExpect(jsonPath("$.analysis.importantMoments[1].loss").doesNotExist())
				.andExpect(jsonPath("$.analysis.importantMoments[2].ply").value(3))
				.andExpect(jsonPath("$.analysis.importantMoments[2].bestMove").value("b1c3"))
				.andExpect(jsonPath("$.analysis.importantMoments[2].playedMove").doesNotExist())
				.andExpect(jsonPath("$.analysis.importantMoments[2].classification").value("MISSED_MATE"))
				.andExpect(jsonPath("$.analysis.importantMoments[2].loss").doesNotExist())
				.andExpect(jsonPath("$.analysis.importantMoments[2].mateBefore").value(4))
				.andExpect(jsonPath("$.analysis.importantMoments[2].mateAfter").value(-2))
				.andExpect(jsonPath("$.analysis.importantMoments[2].bestMoveMate").value(2))
				.andExpect(jsonPath("$.analysis.importantMoments[2].playedMoveMate").value(-3))
				.andExpect(jsonPath("$.analysis.importantMoments[3].ply").value(5))
				.andExpect(jsonPath("$.analysis.importantMoments[3].playedMove").doesNotExist())
				.andExpect(jsonPath("$.analysis.importantMoments[3].classification").value("CHECKMATE"))
				.andExpect(jsonPath("$.analysis.importantMoments[3].bestMove").doesNotExist())
				.andExpect(jsonPath("$.analysis.importantMoments[3].mateAfter").value(0))
				.andExpect(jsonPath("$.commentaryStatus").value("SUCCESS"))
				.andExpect(jsonPath("$.commentary.intro").value("Intro"))
				.andExpect(jsonPath("$.commentary.commentary").isEmpty())
				.andExpect(jsonPath("$.commentary.outro").value("Outro"))
				.andExpect(jsonPath("$.commentaryError").doesNotExist())
				.andExpect(jsonPath("$.game").doesNotExist())
				.andExpect(jsonPath("$.moves").doesNotExist())
				.andExpect(jsonPath("$.totalPlies").doesNotExist())
				.andExpect(jsonPath("$.classificationCounts").doesNotExist());

		verify(chessAnalysisService, times(1)).analyze(PGN);
	}

	@Test
	void compactJsonDefaultAcceptsExistingRequestDtoAndMapsOnlyOneAnalysis() throws Exception {
		mockMvc.perform(post("/api/chess/analyze")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"pgn\":\"" + PGN.replace("\n", "\\n").replace("\"", "\\\"") + "\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.*", hasSize(4)))
				.andExpect(jsonPath("$.analysis.pgn").value(PGN))
				.andExpect(jsonPath("$.analysis.importantMoments[0].ply").value(1))
				.andExpect(jsonPath("$.analysis.importantMoments[0].playedMove").doesNotExist())
				.andExpect(jsonPath("$.commentaryStatus").value("SUCCESS"))
				.andExpect(jsonPath("$.commentary.intro").value("Intro"));

		verify(chessAnalysisService, times(1)).analyze(PGN);
	}

	@Test
	void compactResponseKeepsAnEmptyImportantMomentsArray() throws Exception {
		String noMomentsPgn = "[White \"Player A\"]\n[Black \"Player B\"]\n\n1. e4 *";
		when(chessAnalysisService.analyze(noMomentsPgn)).thenReturn(
				new ChessAnalysisResponse("Player A", "Player B", "*", null, null, null,
						List.of(), List.of()));

		mockMvc.perform(post("/api/chess/analyze")
				.contentType(MediaType.TEXT_PLAIN)
				.content(noMomentsPgn))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.*", hasSize(4)))
				.andExpect(jsonPath("$.analysis.pgn").value(noMomentsPgn))
				.andExpect(jsonPath("$.analysis.importantMoments", org.hamcrest.Matchers.empty()))
				.andExpect(jsonPath("$.commentaryStatus").value("SUCCESS"));

		verify(chessAnalysisService, times(1)).analyze(noMomentsPgn);
	}

	private ChessAnalysisResponse analysis() {
		MoveAnalysis ordinary = new MoveAnalysis(1, "e2e4", "e2e4", "before-fen", "after-fen",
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
				List.of(ordinary, unavailable, mate, checkmate));
	}
}
