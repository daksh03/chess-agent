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

@RestController
@RequestMapping("/api/chess")
public class ChessController {

	private final ChessAnalysisService chessAnalysisService;

	public ChessController(ChessAnalysisService chessAnalysisService) {
		this.chessAnalysisService = chessAnalysisService;
	}

	@PostMapping(value = "/analyze", consumes = MediaType.TEXT_PLAIN_VALUE)
	public Object analyze(@RequestBody String pgn,
			@RequestParam(defaultValue = "compact") String format) {
		return analyzeInFormat(pgn, format);
	}

	@PostMapping(value = "/analyze", consumes = MediaType.APPLICATION_JSON_VALUE)
	public Object analyzeJson(@RequestBody ChessAnalysisRequest request,
			@RequestParam(defaultValue = "compact") String format) {
		return analyzeInFormat(request.pgn(), format);
	}

	private Object analyzeInFormat(String pgn, String format) {
		return switch (format.toLowerCase(java.util.Locale.ROOT)) {
			case "compact" -> CompactChessAnalysisResponse.from(chessAnalysisService.analyze(pgn));
			case "detailed" -> chessAnalysisService.analyze(pgn);
			default -> throw new IllegalArgumentException("Analysis format must be 'compact' or 'detailed'");
		};
	}
}
