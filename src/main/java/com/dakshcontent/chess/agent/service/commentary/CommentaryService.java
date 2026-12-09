package com.dakshcontent.chess.agent.service.commentary;

import org.springframework.stereotype.Service;

import com.dakshcontent.chess.agent.dto.commentary.CommentaryResponse;
import com.dakshcontent.chess.agent.dto.response.CompactChessAnalysisResponse;

@Service
public class CommentaryService {

	private final GeminiClient geminiClient;
	private final CommentaryPromptBuilder promptBuilder;

	public CommentaryService(GeminiClient geminiClient, CommentaryPromptBuilder promptBuilder) {
		this.geminiClient = geminiClient;
		this.promptBuilder = promptBuilder;
	}

	public CommentaryResponse generate(CompactChessAnalysisResponse analysis) {
		if (analysis == null) {
			throw new IllegalArgumentException("Chess analysis request is required");
		}
		if (analysis.pgn() == null || analysis.pgn().isBlank()) {
			throw new IllegalArgumentException("PGN is required");
		}
		if (analysis.importantMoments() == null) {
			throw new IllegalArgumentException("importantMoments is required");
		}
		return geminiClient.generate(
				promptBuilder.buildSystemInstructions(),
				promptBuilder.buildUserPrompt(analysis),
				analysis);
	}
}
