package com.dakshcontent.chess.agent.service.commentary;

public class GeminiCommentaryException extends RuntimeException {

	public GeminiCommentaryException(String message) {
		super(message);
	}

	public GeminiCommentaryException(String message, Throwable cause) {
		super(message, cause);
	}
}
