package com.dakshcontent.chess.agent.controller;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.dakshcontent.chess.agent.dto.ChessAnalysisRequest;
import com.dakshcontent.chess.agent.dto.response.CompactChessAnalysisResponse;
import com.dakshcontent.chess.agent.service.ChessAnalysisService;
import com.dakshcontent.chess.agent.service.PgnService;

@RestController
@RequestMapping("/api/chess")
public class ChessController {

	private final ChessAnalysisService chessAnalysisService;
	private final PgnService pgnService;

	public ChessController(ChessAnalysisService chessAnalysisService, PgnService pgnService) {
		this.chessAnalysisService = chessAnalysisService;
		this.pgnService = pgnService;
	}

	@PostMapping(value = "/analyze", consumes = MediaType.TEXT_PLAIN_VALUE)
	public Object analyze(@RequestBody String pgn,
			@RequestParam(defaultValue = "false") boolean detail) {
		return analyzeInFormat(pgn, detail);
	}

	@PostMapping(value = "/analyze", consumes = MediaType.APPLICATION_JSON_VALUE)
	public Object analyzeJson(@RequestBody ChessAnalysisRequest request,
			@RequestParam(defaultValue = "false") boolean detail) {
		return analyzeInFormat(request.pgn(), detail);
	}

	private Object analyzeInFormat(String pgn, boolean detail) {
		var analysis = chessAnalysisService.analyze(pgn);
		return detail ? analysis : CompactChessAnalysisResponse.from(
				analysis,
				pgnService.getHeader(pgn, "WhiteElo"),
				pgnService.getHeader(pgn, "BlackElo"),
				pgnService.getHeader(pgn, "Termination"));
	}
}
