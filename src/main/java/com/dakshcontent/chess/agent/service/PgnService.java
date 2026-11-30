package com.dakshcontent.chess.agent.service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

import com.github.bhlangonijr.chesslib.Board;
import com.github.bhlangonijr.chesslib.move.Move;
import com.github.bhlangonijr.chesslib.move.MoveList;

@Service
public class PgnService {

	public MoveList parseMoves(String pgn) {
		if (pgn == null || pgn.isBlank()) {
			throw new IllegalArgumentException("PGN must not be empty");
		}

		String initialFen = getHeader(pgn, "FEN");
		MoveList moveList = initialFen == null ? new MoveList() : new MoveList(initialFen);
		String movesOnly = extractMoves(pgn);
		if (movesOnly.isBlank()) {
			throw new IllegalArgumentException("PGN does not contain any moves");
		}

		try {
			moveList.loadFromSan(movesOnly);
		} catch (RuntimeException e) {
			throw new IllegalArgumentException("PGN contains invalid or unsupported moves", e);
		}

		return moveList;
	}

	public List<String> getPositionsBeforeMoves(MoveList moves) {
		Board board = createBoard(moves);
		List<String> positions = new ArrayList<>();

		for (Move move : moves) {
			positions.add(board.getFen());
			board.doMove(move);
		}

		return positions;
	}

	public List<String> getPositions(MoveList moves) {
		Board board = createBoard(moves);
		List<String> positions = new ArrayList<>();

		for (Move move : moves) {
			board.doMove(move);
			positions.add(board.getFen());
		}

		return positions;
	}

	public String getHeader(String pgn, String headerName) {
		if (pgn == null || headerName == null) {
			return null;
		}

		Pattern pattern = Pattern.compile("(?m)^\\[" + Pattern.quote(headerName) + "\\s+\"([^\"]*)\"\\]$");
		Matcher matcher = pattern.matcher(pgn);

		return matcher.find() ? matcher.group(1) : null;
	}

	private Board createBoard(MoveList moves) {
		Board board = new Board();
		if (moves.getStartFen() != null) {
			board.loadFromFen(moves.getStartFen());
		}
		return board;
	}

	private String extractMoves(String pgn) {
		StringBuilder withoutHeaders = new StringBuilder();
		for (String line : pgn.split("\\R")) {
			if (!line.stripLeading().startsWith("[")) {
				withoutHeaders.append(line).append('\n');
			}
		}

		String moves = stripCommentsAndVariations(withoutHeaders.toString());
		moves = moves.replaceAll("\\$\\d+", " ");
		moves = moves.replaceAll("\\d+\\.(?:\\.\\.)?", " ");
		moves = moves.replaceAll("(?<!\\S)(?:1-0|0-1|1/2-1/2|\\*)(?!\\S)", " ");
		moves = moves.replaceAll("(?<=\\S)[!?]+(?=\\s|$)", " ");
		return moves.replaceAll("\\s+", " ").trim();
	}

	private String stripCommentsAndVariations(String input) {
		StringBuilder output = new StringBuilder(input.length());
		int braceDepth = 0;
		int variationDepth = 0;
		boolean semicolonComment = false;

		for (int i = 0; i < input.length(); i++) {
			char character = input.charAt(i);

			if (semicolonComment) {
				if (character == '\n' || character == '\r') {
					semicolonComment = false;
					output.append(' ');
				}
				continue;
			}

			if (braceDepth > 0) {
				if (character == '{') {
					braceDepth++;
				} else if (character == '}') {
					braceDepth--;
				}
				continue;
			}

			if (character == ';') {
				semicolonComment = true;
			} else if (character == '{') {
				braceDepth = 1;
			} else if (character == '(') {
				variationDepth++;
			} else if (character == ')' && variationDepth > 0) {
				variationDepth--;
			} else if (variationDepth == 0) {
				output.append(character);
			}
		}

		if (braceDepth > 0 || variationDepth > 0) {
			throw new IllegalArgumentException("PGN contains an unclosed comment or variation");
		}

		return output.toString();
	}
}
