package faang.school.postservice.controller.post;

import faang.school.postservice.dto.post.PostContentRequest;
import faang.school.postservice.dto.post.PostResponse;
import faang.school.postservice.service.post.PostService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/posts")
public class PostController {
    private final PostService postService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PostResponse create(
            @RequestHeader("x-user-id") long authorId,
            @Valid @RequestBody PostContentRequest request
    ) {
        return postService.create(authorId, request.content());
    }

    @GetMapping("/{id}")
    public PostResponse find(@PathVariable long id) {
        return postService.findById(id);
    }

    @PatchMapping("/{id}")
    public PostResponse update(
            @PathVariable long id,
            @RequestHeader("x-user-id") long userId,
            @Valid @RequestBody PostContentRequest request
    ) {
        return postService.update(id, userId, request.content());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable long id, @RequestHeader("x-user-id") long userId) {
        postService.delete(id, userId);
    }
}
