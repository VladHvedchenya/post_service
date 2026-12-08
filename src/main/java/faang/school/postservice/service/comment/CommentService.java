package faang.school.postservice.service.comment;

import faang.school.postservice.dto.comment.CommentPageResponse;
import faang.school.postservice.dto.comment.CommentResponse;
import faang.school.postservice.exception.DataValidationException;
import faang.school.postservice.model.Comment;
import faang.school.postservice.model.Post;
import faang.school.postservice.repository.CommentRepository;
import faang.school.postservice.service.post.PostService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class CommentService {
    private final PostService postService;
    private final CommentRepository commentRepository;

    @Transactional
    public CommentResponse create(long postId, long userId, String content) {
        Post post = postService.findVisiblePostForUpdate(postId);
        Comment comment = Comment.builder()
                .post(post)
                .authorId(userId)
                .content(content)
                .build();
        return toResponse(commentRepository.save(comment));
    }

    @Transactional(readOnly = true)
    public CommentPageResponse list(long postId, int page, int size) {
        if (page < 0 || size < 1 || size > 50 || (long) page * size > Integer.MAX_VALUE) {
            throw new DataValidationException("Invalid comment page or size");
        }
        postService.findVisiblePost(postId);
        Slice<CommentResponse> comments = commentRepository.findCommentPage(postId, PageRequest.of(page, size));
        return new CommentPageResponse(comments.getContent(), comments.hasNext());
    }

    @Transactional(readOnly = true)
    public CommentResponse find(long postId, long commentId) {
        validateCommentId(commentId);
        postService.findVisiblePost(postId);
        return toResponse(findComment(postId, commentId));
    }

    @Transactional
    public CommentResponse update(long postId, long commentId, long userId, String content) {
        Comment comment = findOwnedCommentForUpdate(postId, commentId, userId);
        comment.setContent(content);
        return toResponse(comment);
    }

    @Transactional
    public void delete(long postId, long commentId, long userId) {
        commentRepository.delete(findOwnedCommentForUpdate(postId, commentId, userId));
    }

    private Comment findOwnedCommentForUpdate(long postId, long commentId, long userId) {
        validateCommentId(commentId);
        postService.findVisiblePostForUpdate(postId);
        Comment comment = findComment(postId, commentId);
        if (comment.getAuthorId() != userId) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return comment;
    }

    private Comment findComment(long postId, long commentId) {
        return commentRepository.findByIdAndPost_Id(commentId, postId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private void validateCommentId(long commentId) {
        if (commentId <= 0) {
            throw new DataValidationException("Comment id must be positive");
        }
    }

    private CommentResponse toResponse(Comment comment) {
        return new CommentResponse(
                comment.getId(),
                comment.getPost().getId(),
                comment.getAuthorId(),
                comment.getContent(),
                comment.getCreatedAt());
    }
}
