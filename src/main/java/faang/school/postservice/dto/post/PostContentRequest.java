package faang.school.postservice.dto.post;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Null;
import jakarta.validation.constraints.Size;

public record PostContentRequest(
        @NotBlank @Size(max = 4096) String content,
        @Null(message = "Project posts are not supported") Long projectId
) {
}
