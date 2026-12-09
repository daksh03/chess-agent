package com.dakshcontent.chess.agent.controller;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.dakshcontent.chess.agent.dto.commentary.CommentaryResponse;
import com.dakshcontent.chess.agent.dto.response.CompactChessAnalysisResponse;
import com.dakshcontent.chess.agent.service.commentary.CommentaryService;

@RestController
@RequestMapping("/api/chess")
public class CommentaryController {

	private final CommentaryService commentaryService;

	public CommentaryController(CommentaryService commentaryService) {
		this.commentaryService = commentaryService;
	}

	@PostMapping(value = "/commentary", consumes = MediaType.APPLICATION_JSON_VALUE)
	public CommentaryResponse commentary(@RequestBody CompactChessAnalysisResponse analysis) {
		return commentaryService.generate(analysis);
	}
}
