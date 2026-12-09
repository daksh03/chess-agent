package com.dakshcontent.chess.agent.dto.commentary;

import java.util.List;

public record CommentaryResponse(String intro, List<CommentaryEntry> commentary, String outro) {
}
