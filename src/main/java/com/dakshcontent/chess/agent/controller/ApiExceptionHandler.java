package com.dakshcontent.chess.agent.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.dakshcontent.chess.agent.service.AnalysisTimeoutException;

@RestControllerAdvice
public class ApiExceptionHandler {

	@ExceptionHandler(AnalysisTimeoutException.class)
	public ProblemDetail handleAnalysisTimeout(AnalysisTimeoutException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.GATEWAY_TIMEOUT, exception.getMessage());
	}

	@ExceptionHandler(IllegalArgumentException.class)
	public ProblemDetail handleInvalidRequest(IllegalArgumentException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
	}
}
