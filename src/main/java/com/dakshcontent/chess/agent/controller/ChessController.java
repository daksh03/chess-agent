package com.dakshcontent.chess.agent.controller;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.dakshcontent.chess.agent.dto.ChessAnalysisRequest;
import com.dakshcontent.chess.agent.dto.response.ChessAnalysisResponse;
import com.dakshcontent.chess.agent.service.ChessAnalysisService;

@RestController
@RequestMapping("/api/chess")
public class ChessController {

	private final ChessAnalysisService chessAnalysisService;

	public ChessController(ChessAnalysisService chessAnalysisService) {
		this.chessAnalysisService = chessAnalysisService;
	}

	@PostMapping(value = "/analyze", consumes = MediaType.TEXT_PLAIN_VALUE)
	public ChessAnalysisResponse analyze(@RequestBody String pgn) {
		return chessAnalysisService.analyze(pgn);
	}

	@PostMapping(value = "/analyze", consumes = MediaType.APPLICATION_JSON_VALUE)
	public ChessAnalysisResponse analyzeJson(@RequestBody ChessAnalysisRequest request) {
		return chessAnalysisService.analyze(request.pgn());
	}
}
