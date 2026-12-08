package faang.school.postservice.repository;

import faang.school.postservice.dto.comment.CommentResponse;
import faang.school.postservice.model.Comment;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;

import java.util.List;
import java.util.Optional;

public interface CommentRepository extends CrudRepository<Comment, Long> {

    Optional<Comment> findByIdAndPost_Id(long id, long postId);

    @Query("""
            SELECT new faang.school.postservice.dto.comment.CommentResponse(
                c.id, c.post.id, c.authorId, c.content, c.createdAt
            )
            FROM Comment c WHERE c.post.id = :postId
            ORDER BY c.createdAt DESC, c.id DESC
            """)
    Slice<CommentResponse> findCommentPage(long postId, Pageable pageable);

    @Query("SELECT c FROM Comment c WHERE c.post.id = :postId")
    List<Comment> findAllByPostId(long postId);
}
