package faang.school.postservice.repository;

import faang.school.postservice.model.Like;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

public interface LikeRepository extends CrudRepository<Like, Long> {
    @Modifying
    @Query(value = """
            INSERT INTO likes (post_id, user_id)
            VALUES (:postId, :userId)
            ON CONFLICT (post_id, user_id) WHERE post_id IS NOT NULL AND comment_id IS NULL
            DO NOTHING
            """, nativeQuery = true)
    void addPostLike(long postId, long userId);

    @Modifying
    @Query(value = """
            DELETE FROM likes WHERE post_id = :postId AND user_id = :userId AND comment_id IS NULL
            """, nativeQuery = true)
    void removePostLike(long postId, long userId);

    long countByPostIdAndCommentIsNull(long postId);

    @Transactional
    void deleteByPostIdAndUserId(long postId, long userId);

    @Transactional
    void deleteByCommentIdAndUserId(long commentId, long userId);

    Optional<Like> findByPostIdAndUserId(long postId, long userId);

    Optional<Like> findByCommentIdAndUserId(long commentId, long userId);
}
