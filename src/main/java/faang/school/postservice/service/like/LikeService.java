package faang.school.postservice.service.like;

import faang.school.postservice.repository.LikeRepository;
import faang.school.postservice.service.post.PostService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class LikeService {
    private final PostService postService;
    private final LikeRepository likeRepository;

    @Transactional
    public void add(long postId, long userId) {
        postService.findVisiblePostForUpdate(postId);
        likeRepository.addPostLike(postId, userId);
    }

    @Transactional
    public void remove(long postId, long userId) {
        postService.findVisiblePostForUpdate(postId);
        likeRepository.removePostLike(postId, userId);
    }

    @Transactional(readOnly = true)
    public long count(long postId) {
        postService.findVisiblePost(postId);
        return likeRepository.countByPostIdAndCommentIsNull(postId);
    }
}
