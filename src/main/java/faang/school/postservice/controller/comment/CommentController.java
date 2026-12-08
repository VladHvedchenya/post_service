package faang.school.postservice.controller.comment;

import faang.school.postservice.dto.comment.CommentContentRequest;
import faang.school.postservice.dto.comment.CommentPageResponse;
import faang.school.postservice.dto.comment.CommentResponse;
import faang.school.postservice.service.comment.CommentService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/posts/{postId}/comments")
public class CommentController {
    private final CommentService commentService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CommentResponse create(
            @PathVariable long postId,
            @RequestHeader("x-user-id") long userId,
            @Valid @RequestBody CommentContentRequest request
    ) {
        return commentService.create(postId, userId, request.content());
    }

    @GetMapping
    public CommentPageResponse list(
            @PathVariable long postId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return commentService.list(postId, page, size);
    }

    @GetMapping("/{commentId}")
    public CommentResponse find(@PathVariable long postId, @PathVariable long commentId) {
        return commentService.find(postId, commentId);
    }

    @PatchMapping("/{commentId}")
    public CommentResponse update(
            @PathVariable long postId,
            @PathVariable long commentId,
            @RequestHeader("x-user-id") long userId,
            @Valid @RequestBody CommentContentRequest request
    ) {
        return commentService.update(postId, commentId, userId, request.content());
    }

    @DeleteMapping("/{commentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(
            @PathVariable long postId,
            @PathVariable long commentId,
            @RequestHeader("x-user-id") long userId
    ) {
        commentService.delete(postId, commentId, userId);
    }
}
