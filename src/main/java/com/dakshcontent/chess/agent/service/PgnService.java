package com.dakshcontent.chess.agent.service;

import com.github.bhlangonijr.chesslib.Board;
import com.github.bhlangonijr.chesslib.move.Move;
import com.github.bhlangonijr.chesslib.move.MoveList;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class PgnService {

	public MoveList parseMoves(String pgn) {

		MoveList moveList = new MoveList();

		String movesOnly = extractMoves(pgn);

		moveList.loadFromSan(movesOnly);

		return moveList;
	}

	public List<String> getPositionsBeforeMoves(MoveList moves) {

		Board board = new Board();

		List<String> positions = new ArrayList<>();

		for (Move move : moves) {

			// Position before the move
			positions.add(board.getFen());

			// Play the move
			board.doMove(move);
		}

		return positions;
	}

	public List<String> getPositions(MoveList moves) {

		Board board = new Board();

		List<String> positions = new ArrayList<>();

		for (Move move : moves) {

			board.doMove(move);

			// Position after the move
			positions.add(board.getFen());
		}

		return positions;
	}

	public String getHeader(String pgn, String headerName) {

		Pattern pattern = Pattern.compile("(?m)^\\[" + Pattern.quote(headerName) + "\\s+\"([^\"]*)\"\\]$");

		Matcher matcher = pattern.matcher(pgn);

		if (matcher.find()) {
			return matcher.group(1);
		}

		return null;
	}

	private String extractMoves(String pgn) {

		String moves = pgn;

		// Remove PGN headers
		moves = moves.replaceAll("(?m)^\\[.*]$", "");

		// Remove comments
		moves = moves.replaceAll("\\{[^}]*}", "");

		// Remove variations
		moves = moves.replaceAll("\\([^)]*\\)", "");

		// Remove result
		moves = moves.replaceAll("\\b(1-0|0-1|1/2-1/2|\\*)\\b", "");
		
		moves = moves.replaceAll("\\s+", " ");

		return moves.trim();
	}
}