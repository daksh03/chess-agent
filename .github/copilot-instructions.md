# GitHub Copilot Development Instructions

## 1. Project Overview

This project is a Spring Boot-based Chess Analysis application.

Its primary purpose is to:
- Accept chess games in PGN format.
- Parse PGN files and extract played moves.
- Analyze chess positions using the Stockfish chess engine.
- Identify important chess moments, mistakes, inaccuracies, blunders, and other significant events.
- Generate structured chess analysis that can later be used to produce YouTube video commentary.
- Eventually integrate an LLM through Spring AI to generate human-friendly chess commentary.

The application should prioritize chess correctness, reliability, maintainability, and testability.

## 2. General Development Rules

Follow these rules whenever implementing or modifying code:

1. Understand the existing implementation before making changes.
2. Follow the existing project architecture and coding conventions.
3. Prefer small, focused changes over large refactoring.
4. Do not introduce unnecessary dependencies.
5. Do not duplicate existing functionality.
6. Use meaningful class, method, and variable names.
7. Follow SOLID principles where appropriate.
8. Keep business logic out of controllers.
9. Use constructor injection for Spring dependencies.
10. Handle exceptions explicitly and provide meaningful error messages.
11. Avoid swallowing exceptions or silently ignoring failures.
12. Do not introduce breaking API changes unless explicitly requested.
13. Do not modify unrelated files.
14. Do not assume that code works simply because it compiles.
15. Never fabricate chess analysis or engine evaluation results.

Before implementing a feature, inspect the relevant classes, interfaces, DTOs, configuration, and existing tests.

## 3. Mandatory PROJECT_CHANGES.md Update

**This is a mandatory requirement for every code change.**

Whenever you modify, add, or remove any project functionality, you MUST update `../PROJECT_CHANGES.md` in the same task.

This applies to:
- New features.
- Bug fixes.
- Refactoring.
- API changes.
- DTO changes.
- Configuration changes.
- Stockfish integration changes.
- PGN parser changes.
- Dependency changes.
- Test additions or modifications.
- Performance improvements.
- Exception-handling changes.

### What to include

For every change, document:

1. **Date:** Date of the change.
2. **Change type:** Feature, bug fix, refactoring, testing, configuration, etc.
3. **Files changed:** Important classes and configuration files.
4. **Description:** What was changed.
5. **Reason:** Why the change was necessary.
6. **Testing:** Tests added and tests executed.
7. **Impact:** Any behavioral or API changes.

Use this format:

### [Feature/Bug Fix Name]

- **Date:** YYYY-MM-DD
- **Type:** Feature / Bug Fix / Refactoring / Testing
- **Files Changed:**
  - `ClassName.java`
  - `AnotherClass.java`
- **Description:**
  - Explain what changed.
- **Reason:**
  - Explain why the change was needed.
- **Testing:**
  - List tests added.
  - List tests executed and their results.
- **Impact:**
  - Explain any impact on existing functionality.

### Important rules

- Never overwrite or remove previous entries.
- Append new entries to the existing change history.
- Do not claim tests passed if they were not executed.
- Clearly distinguish between tests written and tests executed.
- If a change has no functional impact, explain that.
- Update the file before considering the task complete.

**A code change without a corresponding PROJECT_CHANGES.md update is an incomplete task.**

## 4. Testing Requirements

Every new feature or bug fix must include appropriate tests.

Do not write tests only to increase code coverage. Tests must verify actual application behavior.

### 4.1 Unit Testing

Use:
- JUnit 5
- Mockito
- AssertJ

Write unit tests for business logic and individual service components.

Test:
- Successful execution.
- Invalid inputs.
- Null and empty inputs where applicable.
- Boundary conditions.
- Exception scenarios.
- Unexpected dependency behavior.

### 4.2 PGN Parser Testing

Whenever PGN parsing functionality changes, verify:

- Standard PGN parsing.
- Multiple games where supported.
- White and Black move extraction.
- PGN comments inside `{}`.
- Semicolon comments.
- Variations inside parentheses.
- Nested variations.
- NAG annotations such as `$1` and `$2`.
- Move annotations such as `!`, `?`, `!!`, and `??`.
- Move numbering.
- PGN headers.
- Custom starting positions using FEN.
- Games starting with Black to move.
- Empty PGN input.
- Malformed PGN input.
- Incomplete or invalid variations.

Variations must not accidentally become part of the mainline played moves.

### 4.3 Stockfish Integration Testing

Stockfish must be treated as an external process.

Whenever Stockfish integration changes, test:

- Successful engine startup.
- UCI initialization.
- Engine readiness.
- Position submission using FEN or move sequences.
- Successful position analysis.
- Best move extraction.
- Evaluation extraction.
- Principal variation extraction.
- Engine depth handling.
- Engine timeout.
- Invalid executable path.
- Engine process termination.
- Unexpected engine termination.
- Malformed engine output.
- Resource cleanup after successful analysis.
- Resource cleanup after exceptions.

Verify that a reused engine process does not leak state between positions or games.

Test concurrent requests if the implementation supports concurrent analysis.

Use mocks for isolated unit tests, but maintain integration tests that execute a real Stockfish binary.

Do not make all Stockfish tests depend on mocked responses.

### 4.4 Chess Evaluation Testing

Chess evaluations must consistently use the application's configured evaluation perspective.

Verify:

- White-to-move positions.
- Black-to-move positions.
- White as the configured player.
- Black as the configured player.
- Positive evaluations.
- Negative evaluations.
- Zero evaluations.
- Mate scores.
- Positions starting from custom FEN.
- Evaluation changes between consecutive moves.

Be particularly careful about evaluation sign conversion.

Do not assume that Stockfish evaluations are always expressed from White's perspective without checking the actual score format and application logic.

### 4.5 Move Classification Testing

Whenever move classification changes, test:

- Excellent moves.
- Good moves.
- Inaccuracies.
- Mistakes.
- Blunders.
- Forced moves.
- Checkmate positions.
- Winning and losing positions.
- Evaluation changes near classification thresholds.

Test threshold boundaries explicitly.

Avoid hardcoding classifications based on assumptions that have not been verified against the existing classification logic.

### 4.6 Critical Moment Detection Testing

The application should identify meaningful moments rather than generating unnecessary commentary for every move.

Test:
- Significant evaluation swings.
- Tactical opportunities.
- Blunders and mistakes.
- Major material changes.
- Checkmate threats.
- Opening-to-middlegame transitions.
- Middlegame-to-endgame transitions.
- Repeated or insignificant evaluation changes.

Avoid generating duplicate critical moments for the same event.

### 4.7 REST API Testing

Use Spring Boot Test and MockMvc where appropriate.

Test:

- Valid `text/plain` PGN requests.
- Valid JSON requests.
- Empty request bodies.
- Invalid PGN input.
- Invalid JSON.
- Missing required fields.
- Invalid player configuration.
- Unsupported content types.
- Appropriate HTTP status codes.
- Consistent error response structures.
- Unexpected internal exceptions.

Do not expose internal stack traces or sensitive implementation details in API responses.

### 4.8 Configuration Testing

Whenever configuration changes, verify:

- Default values.
- Custom environment variables.
- Missing values.
- Invalid values.
- Stockfish executable configuration.
- Engine depth configuration.
- Engine timeout configuration.
- Server port configuration.

The application must provide clear configuration errors when required settings are invalid.

## 5. Integration Testing

Important application workflows must be tested end to end.

At minimum, maintain an integration test that:

1. Submits a valid PGN.
2. Parses the PGN.
3. Extracts the mainline moves.
4. Generates the correct chess positions.
5. Sends positions to Stockfish.
6. Retrieves engine evaluations.
7. Classifies moves.
8. Identifies critical moments.
9. Produces the expected structured API response.

Use an actual PGN game for integration testing.

Where possible, verify selected positions independently using Stockfish.

Do not rely exclusively on mocked engine responses for end-to-end correctness.

## 6. Stockfish Process Management

Follow these principles:

- Use `ProcessBuilder` or the existing engine integration mechanism.
- Avoid starting unnecessary engine processes.
- Ensure engine communication follows the UCI protocol.
- Properly handle standard output and error streams.
- Prevent indefinite blocking while waiting for engine responses.
- Implement bounded timeouts.
- Properly terminate processes when required.
- Clean up resources in success and failure scenarios.
- Avoid concurrent access to a single engine process unless synchronization is explicitly implemented.
- Never assume that an engine response belongs to the current request without proper request and lifecycle management.

Prefer a clear separation between engine communication, chess analysis, and business logic.

## 7. Spring Boot Architecture

Maintain separation of responsibilities.

Prefer the following conceptual structure, adapting it to the existing project:

- Controller: HTTP request and response handling.
- Service: Business logic and orchestration.
- Parser: PGN parsing and move extraction.
- Engine: Stockfish process management and UCI communication.
- Analysis: Evaluation and move classification.
- DTO: API request and response models.
- Configuration: Application and engine configuration.
- Exception: Application-specific exceptions and error handling.

Do not introduce additional layers unless they provide meaningful value.

## 8. Spring AI and LLM Integration Guidelines

Future LLM integration should follow these principles:

1. Stockfish is responsible for objective chess analysis.
2. The LLM is responsible for explaining chess concepts in natural language.
3. Never ask the LLM to invent engine evaluations or best moves.
4. Provide the LLM with structured analysis data.
5. Generate structured outputs suitable for video editing.
6. Keep prompts separate from business logic.
7. Prefer structured response formats and DTO validation.
8. Handle LLM timeouts, invalid responses, and unavailable models.
9. Support local LLM providers where practical.
10. Keep the chess-analysis pipeline independent of the LLM provider.

The intended workflow is:

PGN → Stockfish → Critical Moment Detection → Spring AI → Commentary.

The LLM should generally receive only relevant chess moments instead of unnecessary information about every move.

## 9. Performance and Reliability

When changing performance-sensitive components, consider:

- Large PGN files.
- Long chess games.
- Multiple simultaneous requests.
- Stockfish process reuse.
- Engine search depth.
- Request timeouts.
- Memory consumption.
- Thread safety.
- Resource cleanup.

Avoid premature optimization, but never introduce unbounded resource consumption.

## 10. Dependency Management

Before introducing a new dependency:

1. Check whether the functionality already exists in the project.
2. Check whether Spring Boot or an existing library provides the functionality.
3. Prefer actively maintained libraries.
4. Check compatibility with the project's Java and Spring Boot versions.
5. Explain why the dependency is needed.

Do not upgrade unrelated dependencies without a clear reason.

## 11. Required Workflow for Every Task

Follow this workflow whenever implementing a feature, fixing a bug, or modifying existing code.

### Step 1: Understand

- Read the relevant source files.
- Understand existing behavior.
- Identify affected components.
- Inspect related tests.
- Identify possible regressions.

### Step 2: Plan

- Describe the proposed implementation.
- Identify affected files.
- Identify required tests.
- Avoid unnecessary refactoring.

### Step 3: Implement

- Make focused changes.
- Follow existing conventions.
- Handle exceptions.
- Maintain backward compatibility where possible.

### Step 4: Test

- Add or update relevant tests.
- Run targeted tests.
- Run the complete Maven test suite when possible.
- Fix regressions introduced by the changes.

### Step 5: Review

- Review the complete diff.
- Look for accidental changes.
- Check for unused imports and dependencies.
- Verify exception handling.
- Verify API compatibility.
- Verify that tests cover the changed behavior.

### Step 6: Update PROJECT_CHANGES.md

This step is mandatory.

Append a detailed entry describing all relevant changes and test results.

Never skip this step.

### Step 7: Report

At the end of every task, summarize:

1. What was implemented.
2. Which files were modified.
3. Which tests were added.
4. Which tests were executed.
5. Test execution results.
6. Any tests that could not be executed and why.
7. Confirmation that `../PROJECT_CHANGES.md` was updated.

## 12. Maven Commands

Use the following commands when appropriate:

Run unit tests:

```bash
mvn test
```

Clean and run tests:

```bash
mvn clean test
```

Run the complete verification lifecycle:

```bash
mvn clean verify
```

Run a specific test class:

```bash
mvn -Dtest=StockfishServiceTest test
```

If Maven or Java is unavailable, clearly report that tests could not be executed.

Never claim successful test execution without actual results.

## 13. Definition of Done

A task is considered complete only when:

- The requested functionality is implemented.
- Existing functionality is not unintentionally broken.
- Appropriate tests are added or updated.
- Relevant tests have been executed where the environment allows.
- No known regressions introduced by the change remain.
- Code follows existing project conventions.
- `../PROJECT_CHANGES.md` has been updated.
- A final implementation and testing summary is provided.

**Final mandatory rule: Every code change must have a corresponding entry in PROJECT_CHANGES.md. Never consider a task complete without updating this file.**