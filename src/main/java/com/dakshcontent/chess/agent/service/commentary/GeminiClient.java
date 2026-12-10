package com.dakshcontent.chess.agent.service.commentary;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.dakshcontent.chess.agent.dto.commentary.CommentaryEntry;
import com.dakshcontent.chess.agent.dto.commentary.CommentaryResponse;
import com.dakshcontent.chess.agent.dto.response.CompactChessAnalysisResponse;
import com.google.genai.Client;
import com.google.genai.types.GenerateContentConfig;
import com.google.genai.types.GenerateContentResponse;
import com.google.genai.types.HttpOptions;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public class GeminiClient implements AutoCloseable {

	private static final Logger log = LoggerFactory.getLogger(GeminiClient.class);

	private final Client client;
	private final String model;
	private final int maxOutputTokens;
	private final GenerateContentConfig baseConfig;
	private final ObjectMapper objectMapper;

	public GeminiClient(
			@Value("${gemini.api-key:}") String apiKey,
			@Value("${gemini.model:gemini-2.5-flash-lite}") String model,
			@Value("${gemini.response-timeout-ms:60000}") int responseTimeoutMs,
			@Value("${gemini.max-output-tokens:1500}") int maxOutputTokens,
			ObjectMapper objectMapper) {
		this.model = model;
		this.maxOutputTokens = maxOutputTokens;
		this.objectMapper = objectMapper;
		if (apiKey == null || apiKey.isBlank()) {
			this.client = null;
			this.baseConfig = null;
			return;
		}
		this.client = Client.builder()
				.apiKey(apiKey)
				.build();
		HttpOptions httpOptions = HttpOptions.builder()
				.timeout(responseTimeoutMs)
				.build();
		this.baseConfig = GenerateContentConfig.builder()
				.httpOptions(httpOptions)
				.maxOutputTokens(maxOutputTokens)
				.responseMimeType("application/json")
				.responseJsonSchema(commentarySchema())
				.build();
	}

	public CommentaryResponse generate(
			String systemInstructions,
			String userPrompt,
			CompactChessAnalysisResponse analysis) {
		if (client == null) {
			throw new IllegalStateException("GEMINI_API_KEY is not configured");
		}
		try {
			GenerateContentConfig config = baseConfig.toBuilder()
					.systemInstruction(com.google.genai.types.Content.builder()
							.role("system")
							.parts(com.google.genai.types.Part.fromText(systemInstructions))
							.build())
					.build();
			GenerateContentResponse response = client.models.generateContent(model, userPrompt, config);
			String rawJson = response.text();
			return parseAndValidate(rawJson, analysis);
		} catch (RuntimeException exception) {
			log.error(
				    "Gemini commentary request failed. Exception type: {}, message: {}",
				    exception.getClass().getName(),
				    exception.getMessage(),
				    exception
				);
			throw new GeminiCommentaryException("Gemini commentary request failed", exception);
		}
	}

	private CommentaryResponse parseAndValidate(String rawJson, CompactChessAnalysisResponse analysis) {
		if (rawJson == null || rawJson.isBlank()) {
			throw new GeminiCommentaryException("Gemini returned an empty response");
		}
		try {
			JsonNode root = objectMapper.readTree(rawJson);
			String intro = requiredText(root, "intro");
			String outro = requiredText(root, "outro");
			JsonNode commentary = root.get("commentary");
			if (commentary == null || !commentary.isArray()) {
				throw new GeminiCommentaryException("Gemini commentary JSON is missing the commentary array");
			}
			Set<Integer> suppliedPlies = analysis.importantMoments().stream()
					.map(CompactChessAnalysisResponse.ImportantMoment::ply)
					.collect(Collectors.toSet());
			List<CommentaryEntry> entries = new java.util.ArrayList<>();
			Integer previousPly = null;
			for (JsonNode item : commentary) {
				JsonNode plyNode = item.get("ply");
				JsonNode textNode = item.get("text");
				if (plyNode == null || !plyNode.isInt()) {
					throw new GeminiCommentaryException("A Gemini commentary entry has no integer ply");
				}
				int ply = plyNode.intValue();
				if (!suppliedPlies.contains(ply)) {
					throw new GeminiCommentaryException(
							"Gemini commentary referenced ply " + ply + " that is not an important moment");
				}
				if (previousPly != null && ply <= previousPly) {
					throw new GeminiCommentaryException("Gemini commentary entries are not in ascending ply order");
				}
				if (textNode == null || !textNode.isTextual() || textNode.textValue().isBlank()) {
					throw new GeminiCommentaryException("A Gemini commentary entry has no text");
				}
				entries.add(new CommentaryEntry(ply, textNode.textValue().trim()));
				previousPly = ply;
			}
			entries.sort(Comparator.comparingInt(CommentaryEntry::ply));
			return new CommentaryResponse(intro, List.copyOf(entries), outro);
		} catch (GeminiCommentaryException exception) {
			throw exception;
		} catch (RuntimeException exception) {
			throw new GeminiCommentaryException("Gemini returned invalid commentary JSON", exception);
		}
	}

	private String requiredText(JsonNode root, String field) {
		JsonNode node = root.get(field);
		if (node == null || !node.isTextual() || node.textValue().isBlank()) {
			throw new GeminiCommentaryException("Gemini commentary JSON is missing " + field);
		}
		return node.textValue().trim();
	}

	private Map<String, Object> commentarySchema() {
		Map<String, Object> ply = Map.of("type", "integer");
		Map<String, Object> text = Map.of("type", "string");
		Map<String, Object> entryProperties = Map.of("ply", ply, "text", text);
		Map<String, Object> entry = Map.of(
				"type", "object",
				"properties", entryProperties,
				"required", List.of("ply", "text"));
		Map<String, Object> properties = Map.of(
				"intro", Map.of("type", "string"),
				"commentary", Map.of("type", "array", "items", entry),
				"outro", Map.of("type", "string"));
		return Map.of(
				"type", "object",
				"properties", properties,
				"required", List.of("intro", "commentary", "outro"));
	}

	@Override
	@PreDestroy
	public void close() {
		if (client != null) {
			client.close();
		}
	}
}
