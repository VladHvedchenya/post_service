package faang.school.postservice.dto.comment;

import java.util.List;

public record CommentPageResponse(List<CommentResponse> items, boolean hasNext) {
}
