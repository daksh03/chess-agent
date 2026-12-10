package com.dakshcontent.chess.agent.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.dakshcontent.chess.agent.dto.ChessAnalysisRequest;
import com.dakshcontent.chess.agent.dto.commentary.CommentaryResponse;
import com.dakshcontent.chess.agent.dto.response.ChessAnalysisWithCommentaryResponse;
import com.dakshcontent.chess.agent.dto.response.CompactChessAnalysisResponse;
import com.dakshcontent.chess.agent.service.ChessAnalysisService;
import com.dakshcontent.chess.agent.service.commentary.CommentaryService;

@RestController
@RequestMapping("/api/chess")
public class ChessController {

	private static final Logger log = LoggerFactory.getLogger(ChessController.class);

	private final ChessAnalysisService chessAnalysisService;
	private final CommentaryService commentaryService;

	@Autowired
	public ChessController(ChessAnalysisService chessAnalysisService, CommentaryService commentaryService) {
		this.chessAnalysisService = chessAnalysisService;
		this.commentaryService = commentaryService;
	}

	public ChessController(ChessAnalysisService chessAnalysisService) {
		this.chessAnalysisService = chessAnalysisService;
		this.commentaryService = null;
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
		if (detail) {
			return analysis;
		}

		CompactChessAnalysisResponse compactAnalysis = CompactChessAnalysisResponse.from(pgn, analysis);
		try {
			if (commentaryService == null) {
				throw new IllegalStateException("CommentaryService is not available");
			}
			CommentaryResponse commentary = commentaryService.generate(compactAnalysis);
			return ChessAnalysisWithCommentaryResponse.success(compactAnalysis, commentary);
		} catch (RuntimeException exception) {
			log.warn("Commentary generation failed: {}", exception.getClass().getSimpleName());
			return ChessAnalysisWithCommentaryResponse.failure(compactAnalysis);
		}
	}
}
