package com.dakshcontent.chess.agent.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StockfishServiceTests {

	private final StockfishService service = new StockfishService("missing-stockfish-binary", 1, 1000);

	@Test
	void retainsCentipawnAndMateScoresAsDifferentTypes() throws IOException {
		ChessEvaluation centipawns = service.extractEvaluation("info depth 18 score cp 492 nodes 10");
		ChessEvaluation mate = service.extractEvaluation("info depth 18 score mate 3 nodes 10");

		assertEquals(492, centipawns.centipawns());
		assertNull(centipawns.mate());
		assertNull(mate.centipawns());
		assertEquals(3, mate.mate());
	}

	@Test
	void rejectsMateZeroFromAnActiveEngineSearch() {
		assertThrows(IOException.class, () -> service.extractEvaluation("info depth 18 score mate 0"));
	}

	@Test
	void ignoresBoundedStockfishScoresInsteadOfTreatingThemAsExact() throws IOException {
		StockfishService.SearchInfo lowerBound = service.extractSearchInfo(
				"info depth 18 score cp 700 lowerbound nodes 100");
		StockfishService.SearchInfo upperBound = service.extractSearchInfo(
				"info depth 18 score cp -700 upperbound nodes 100");
		StockfishService.SearchInfo exact = service.extractSearchInfo(
				"info depth 18 score cp 175 nodes 100");

		assertEquals(18, lowerBound.depth());
		assertNull(lowerBound.evaluation());
		assertEquals(18, upperBound.depth());
		assertNull(upperBound.evaluation());
		assertEquals(18, exact.depth());
		assertEquals(175, exact.evaluation().centipawns());
	}

	@Test
	void identifiesCheckmateWithoutStartingStockfish() {
		String checkmateFen = "7k/6Q1/6K1/8/8/8/8/8 b - - 0 1";

		StockfishService.PositionAnalysis analysis = service.analyzePositions(List.of(checkmateFen)).getFirst();

		assertEquals("(none)", analysis.bestMove());
		assertEquals(ChessEvaluation.PositionStatus.CHECKMATE, analysis.evaluation().status());
		assertTrue(analysis.evaluation().whiteWins());
	}

	@Test
	void identifiesCheckWithLegalMovesWithoutTreatingItAsCheckmate() {
		String checkFen = "4k3/8/8/8/8/8/8/4R1K1 b - - 0 1";

		StockfishService.PositionState state = service.getPositionState(checkFen);

		assertEquals(ChessEvaluation.PositionStatus.CHECK, state.status());
		assertNull(state.terminalAnalysis());
	}

	@Test
	void identifiesStalemateWithoutStartingStockfish() {
		String stalemateFen = "7k/5Q2/6K1/8/8/8/8/8 b - - 0 1";

		StockfishService.PositionAnalysis analysis = service.analyzePositions(List.of(stalemateFen)).getFirst();

		assertEquals("(none)", analysis.bestMove());
		assertEquals(ChessEvaluation.PositionStatus.STALEMATE, analysis.evaluation().status());
		assertEquals(0, analysis.evaluation().centipawns());
	}

	@Test
	void searchesPlayedMoveFromSameRootUsingSearchmovesAndOneEngineProcess(@TempDir Path tempDir)
			throws IOException {
		assumePosixShell();
		Path log = tempDir.resolve("uci.log");
		Path executable = createFakeEngine(tempDir, """
				#!/bin/sh
				while IFS= read -r line; do
				  printf '%s\\n' "$line" >> '@LOG@'
				  case "$line" in
				    uci) echo 'id name FakeStockfish'; echo 'uciok' ;;
				    isready) echo 'readyok' ;;
				    'go depth 1') echo 'info depth 1 score cp 100 nodes 10'; echo 'bestmove e2e4' ;;
				    'go searchmoves d2d4 depth 1') echo 'info depth 1 score cp 50 nodes 10'; echo 'bestmove d2d4' ;;
				    quit) exit 0 ;;
				  esac
				done
				""", log);
		StockfishService stockfish = new StockfishService(executable.toString(), 1, 1000);
		String startFen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";
		StockfishService.PlayedMoveRequest request =
				new StockfishService.PlayedMoveRequest(startFen, "d2d4");

		StockfishService.AnalysisBatch batch =
				stockfish.analyzePositionsWithPlayedMoves(List.of(startFen), List.of(request, request));

		assertEquals("e2e4", batch.positionAnalyses().getFirst().bestMove());
		assertEquals(100, batch.matchedMoveAnalyses().get(request).bestMoveScore().centipawns());
		assertEquals(50, batch.matchedMoveAnalyses().get(request).playedMoveScore().centipawns());
		assertEquals(StockfishService.MatchedStatus.AVAILABLE,
				batch.matchedMoveAnalyses().get(request).status());
		List<String> commands = Files.readAllLines(log);
		assertTrue(commands.contains("go depth 1"));
		assertTrue(commands.contains("go searchmoves d2d4 depth 1"));
		assertTrue(commands.indexOf("go depth 1") < commands.indexOf("go searchmoves d2d4 depth 1"));
		assertEquals(1, commands.stream().filter("uci"::equals).count());
		assertEquals(1, commands.stream().filter("go searchmoves d2d4 depth 1"::equals).count());
	}

	@Test
	void reusesRootEvaluationWhenPlayedMoveMatchesBestMove(@TempDir Path tempDir) throws IOException {
		assumePosixShell();
		Path log = tempDir.resolve("best-move-uci.log");
		Path executable = createFakeEngine(tempDir, """
				#!/bin/sh
				while IFS= read -r line; do
				  printf '%s\\n' "$line" >> '@LOG@'
				  case "$line" in
				    uci) echo 'uciok' ;;
				    isready) echo 'readyok' ;;
				    'go depth 1') echo 'info depth 1 score cp 100'; echo 'bestmove e2e4' ;;
				    quit) exit 0 ;;
				  esac
				done
				""", log);
		StockfishService stockfish = new StockfishService(executable.toString(), 1, 1000);
		String startFen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";
		StockfishService.PlayedMoveRequest request =
				new StockfishService.PlayedMoveRequest(startFen, "e2e4");

		StockfishService.MatchedMoveAnalysis result = stockfish
				.analyzePositionsWithPlayedMoves(List.of(startFen), List.of(request))
				.matchedMoveAnalyses().get(request);

		assertEquals(100, result.bestMoveScore().centipawns());
		assertEquals(100, result.playedMoveScore().centipawns());
		assertEquals(StockfishService.MatchedStatus.AVAILABLE, result.status());
		assertNull(result.diagnostic());
		List<String> commands = Files.readAllLines(log);
		assertTrue(commands.contains("go depth 1"));
		assertEquals(0, commands.stream().filter(command -> command.startsWith("go searchmoves ")).count());
	}

	@Test
	void overallDeadlineStopsActiveSearchAndIsDistinctFromPerSearchTimeout(@TempDir Path tempDir)
			throws IOException {
		assumePosixShell();
		Path log = tempDir.resolve("overall-timeout.log");
		Path pidFile = tempDir.resolve("engine.pid");
		Path executable = createFakeEngine(tempDir, """
				#!/bin/sh
				printf '%s\\n' "$$" > '@PID@'
				while IFS= read -r line; do
				  printf '%s\\n' "$line" >> '@LOG@'
				  case "$line" in
				    uci) echo 'uciok' ;;
				    isready) echo 'readyok' ;;
				    'go depth 1') ;;
				    quit) exit 0 ;;
				  esac
				done
				""".replace("@PID@", pidFile.toString()), log);
		StockfishService stockfish = new StockfishService(executable.toString(), 1, 10_000, 2_000);
		String startFen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";
		long startedAt = System.nanoTime();

		AnalysisTimeoutException exception = assertThrows(AnalysisTimeoutException.class,
				() -> stockfish.analyzePositionsWithPlayedMoves(List.of(startFen), List.of()));

		assertTrue(exception.getMessage().contains("overall timeout"));
		assertTrue(Files.readAllLines(log).contains("go depth 1"));
		long enginePid = Long.parseLong(Files.readString(pidFile).trim());
		assertFalse(ProcessHandle.of(enginePid).map(ProcessHandle::isAlive).orElse(false),
				"Stockfish process should be terminated during timeout cleanup");
		assertTrue(java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt) < 5_000);
	}

	@Test
	void overallDeadlineAlsoBoundsMatchedSearchAndStopsEngine(@TempDir Path tempDir) throws IOException {
		assumePosixShell();
		Path log = tempDir.resolve("overall-matched-timeout.log");
		Path pidFile = tempDir.resolve("matched-engine.pid");
		Path executable = createFakeEngine(tempDir, """
				#!/bin/sh
				printf '%s\\n' "$$" > '@PID@'
				while IFS= read -r line; do
				  printf '%s\\n' "$line" >> '@LOG@'
				  case "$line" in
				    uci) echo 'uciok' ;;
				    isready) echo 'readyok' ;;
				    'go depth 1') echo 'info depth 1 score cp 100'; echo 'bestmove e2e4' ;;
				    'go searchmoves d2d4 depth 1') ;;
				    quit) exit 0 ;;
				  esac
				done
				""".replace("@PID@", pidFile.toString()), log);
		StockfishService stockfish = new StockfishService(executable.toString(), 1, 10_000, 2_000);
		String startFen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";
		StockfishService.PlayedMoveRequest request =
				new StockfishService.PlayedMoveRequest(startFen, "d2d4");

		AnalysisTimeoutException exception = assertThrows(AnalysisTimeoutException.class,
				() -> stockfish.analyzePositionsWithPlayedMoves(List.of(startFen), List.of(request)));

		assertTrue(exception.getMessage().contains("overall timeout"));
		List<String> commands = Files.readAllLines(log);
		assertTrue(commands.contains("go depth 1"));
		assertTrue(commands.contains("go searchmoves d2d4 depth 1"));
		long enginePid = Long.parseLong(Files.readString(pidFile).trim());
		assertFalse(ProcessHandle.of(enginePid).map(ProcessHandle::isAlive).orElse(false),
				"Stockfish process should be terminated during matched-search timeout cleanup");
	}

	@Test
	void perSearchTimeoutRemainsDifferentFromOverallAnalysisTimeout(@TempDir Path tempDir)
			throws IOException {
		assumePosixShell();
		Path log = tempDir.resolve("per-search-timeout.log");
		Path executable = createFakeEngine(tempDir, """
				#!/bin/sh
				while IFS= read -r line; do
				  printf '%s\\n' "$line" >> '@LOG@'
				  case "$line" in
				    uci) echo 'uciok' ;;
				    isready) echo 'readyok' ;;
				    'go depth 1') ;;
				    quit) exit 0 ;;
				  esac
				done
				""", log);
		StockfishService stockfish = new StockfishService(executable.toString(), 1, 500, 5_000);
		String startFen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";

		IllegalStateException exception = assertThrows(IllegalStateException.class,
				() -> stockfish.analyzePositionsWithPlayedMoves(List.of(startFen), List.of()));

		assertTrue(exception.getCause().getClass().getSimpleName().equals("StockfishTimeoutException"));
		assertTrue(!exception.getMessage().contains("overall timeout"));
		assertTrue(Files.readAllLines(log).contains("go depth 1"));
	}

	@Test
	void rejectsIllegalPlayedMoveBeforeStartingTheEngine() {
		String startFen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";
		StockfishService.PlayedMoveRequest illegal =
				new StockfishService.PlayedMoveRequest(startFen, "a1a8");

		assertThrows(IllegalArgumentException.class,
				() -> service.analyzePositionsWithPlayedMoves(List.of(startFen), List.of(illegal)));
	}

	@Test
	void treatsBoundedRestrictedScoresAsUnavailable(@TempDir Path tempDir) throws IOException {
		assumePosixShell();
		Path executable = createFakeEngine(tempDir, """
				#!/bin/sh
				while IFS= read -r line; do
				  case "$line" in
				    uci) echo 'uciok' ;;
				    isready) echo 'readyok' ;;
				    'go depth 1') echo 'info depth 1 score cp 100'; echo 'bestmove e2e4' ;;
				    'go searchmoves d2d4 depth 1')
				      echo 'info depth 1 score cp 50 lowerbound'
				      echo 'bestmove d2d4'
				      ;;
				    quit) exit 0 ;;
				  esac
				done
				""", tempDir.resolve("bounds.log"));
		StockfishService stockfish = new StockfishService(executable.toString(), 1, 1000);
		String startFen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";
		StockfishService.PlayedMoveRequest request =
				new StockfishService.PlayedMoveRequest(startFen, "d2d4");

		StockfishService.MatchedMoveAnalysis result = stockfish
				.analyzePositionsWithPlayedMoves(List.of(startFen), List.of(request))
				.matchedMoveAnalyses().get(request);

		assertEquals(StockfishService.MatchedStatus.UNAVAILABLE, result.status());
		assertNull(result.playedMoveScore());
		assertTrue(result.diagnostic().contains("no exact score"));
	}

	@Test
	void restrictedSearchEngineFailureIsReportedAsUnavailable(@TempDir Path tempDir) throws IOException {
		assumePosixShell();
		Path executable = createFakeEngine(tempDir, """
				#!/bin/sh
				while IFS= read -r line; do
				  case "$line" in
				    uci) echo 'uciok' ;;
				    isready) echo 'readyok' ;;
				    'go depth 1') echo 'info depth 1 score cp 100'; echo 'bestmove e2e4' ;;
				    'go searchmoves d2d4 depth 1') exit 1 ;;
				    quit) exit 0 ;;
				  esac
				done
				""", tempDir.resolve("failure.log"));
		StockfishService stockfish = new StockfishService(executable.toString(), 1, 1000);
		String startFen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";
		StockfishService.PlayedMoveRequest request =
				new StockfishService.PlayedMoveRequest(startFen, "d2d4");

		StockfishService.MatchedMoveAnalysis result = stockfish
				.analyzePositionsWithPlayedMoves(List.of(startFen), List.of(request))
				.matchedMoveAnalyses().get(request);

		assertEquals(StockfishService.MatchedStatus.UNAVAILABLE, result.status());
		assertTrue(result.diagnostic().contains("Restricted search failed"));
	}

	@Test
	void cancelsTimedOutRestrictedSearchAndReturnsUnavailableScore(@TempDir Path tempDir)
			throws IOException {
		assumePosixShell();
		Path log = tempDir.resolve("timeout-uci.log");
		Path executable = createFakeEngine(tempDir, """
				#!/bin/sh
				while IFS= read -r line; do
				  printf '%s\\n' "$line" >> '@LOG@'
				  case "$line" in
				    uci) echo 'uciok' ;;
				    isready) echo 'readyok' ;;
				    'go depth 1') echo 'info depth 1 score cp 100'; echo 'bestmove e2e4' ;;
				    'go searchmoves d2d4 depth 1') sleep 2 & ;;
				    stop) echo 'bestmove d2d4' ;;
				    quit) exit 0 ;;
				  esac
				done
				""", log);
		StockfishService stockfish = new StockfishService(executable.toString(), 1, 1500);
		String startFen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";
		StockfishService.PlayedMoveRequest request =
				new StockfishService.PlayedMoveRequest(startFen, "d2d4");

		StockfishService.MatchedMoveAnalysis result = stockfish
				.analyzePositionsWithPlayedMoves(List.of(startFen), List.of(request))
				.matchedMoveAnalyses().get(request);

		assertEquals(StockfishService.MatchedStatus.UNAVAILABLE, result.status());
		assertTrue(result.diagnostic().contains("timed out"));
		assertTrue(Files.readAllLines(log).contains("stop"));
	}

	private Path createFakeEngine(Path directory, String script, Path log) throws IOException {
		Path executable = directory.resolve("fake-stockfish.sh");
		Files.writeString(executable, script.replace("@LOG@", log.toString()));
		if (!executable.toFile().setExecutable(true)) {
			throw new IOException("Could not make fake Stockfish executable");
		}
		return executable;
	}

	private void assumePosixShell() {
		Assumptions.assumeTrue(!System.getProperty("os.name").toLowerCase().contains("win"));
	}
}
