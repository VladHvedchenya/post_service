package faang.school.postservice.dto.comment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CommentContentRequest(
        @NotBlank @Size(max = 4096) String content
) {
}
