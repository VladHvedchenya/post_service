package faang.school.postservice.service.post;

import faang.school.postservice.dto.event.PostCreatedEvent;
import faang.school.postservice.dto.post.PostResponse;
import faang.school.postservice.exception.DataValidationException;
import faang.school.postservice.model.Post;
import faang.school.postservice.repository.PostRepository;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;

@Service
public class PostService {
    private final PostRepository postRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final ExecutorService executorService;
    private final int batchSize;

    public PostService(
            PostRepository postRepository,
            ApplicationEventPublisher eventPublisher,
            @Qualifier("postPublisherExecutorService") ExecutorService executorService,
            @Value("${post-publisher.batch-size}") int batchSize
    ) {
        this.postRepository = postRepository;
        this.eventPublisher = eventPublisher;
        this.executorService = executorService;
        this.batchSize = batchSize;
    }

    @Transactional
    public PostResponse create(long authorId, String content) {
        if (authorId <= 0) {
            throw new DataValidationException("Author id must be positive");
        }

        Post post = Post.builder()
                .content(content)
                .authorId(authorId)
                .published(true)
                .publishedAt(LocalDateTime.now())
                .build();
        Post savedPost = postRepository.save(post);

        eventPublisher.publishEvent(new PostCreatedEvent(
                savedPost.getId(), savedPost.getAuthorId(), savedPost.getProjectId()));
        return toResponse(savedPost);
    }

    @Transactional(readOnly = true)
    public PostResponse findById(long id) {
        return toResponse(findVisiblePost(id));
    }

    @Transactional
    public PostResponse update(long id, long userId, String content) {
        Post post = findOwnedPostForUpdate(id, userId);
        post.setContent(content);
        return toResponse(post);
    }

    @Transactional
    public void delete(long id, long userId) {
        Post post = findOwnedPostForUpdate(id, userId);
        post.setDeleted(true);
    }

    private Post findOwnedPostForUpdate(long id, long userId) {
        Post post = findVisiblePostForUpdate(id);
        if (!Objects.equals(post.getAuthorId(), userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return post;
    }

    public Post findVisiblePost(long id) {
        validatePostId(id);
        return requireVisible(postRepository.findById(id));
    }

    public Post findVisiblePostForUpdate(long id) {
        validatePostId(id);
        return requireVisible(postRepository.findByIdForUpdate(id));
    }

    private void validatePostId(long id) {
        if (id <= 0) {
            throw new DataValidationException("Post id must be positive");
        }
    }

    private Post requireVisible(Optional<Post> candidate) {
        return candidate
                .filter(post -> post.isPublished() && !post.isDeleted())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private PostResponse toResponse(Post post) {
        return new PostResponse(
                post.getId(),
                post.getContent(),
                post.getAuthorId(),
                post.getProjectId(),
                post.isPublished());
    }

    public void publishScheduledPosts() {
        List<Post> posts = postRepository.findReadyToPublish();

        if (posts.isEmpty()) {
            return;
        }

        List<CompletableFuture<Void>> futures = new ArrayList<>();

        for (int i = 0; i < posts.size(); i += batchSize) {
            int toIndex = Math.min(i + batchSize, posts.size());
            List<Post> batch = new ArrayList<>(posts.subList(i, toIndex));
            CompletableFuture<Void> future = CompletableFuture.runAsync(
                    () -> publishBatch(batch),
                    executorService
            );
            futures.add(future);
        }

        CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();
    }

    private void publishBatch(List<Post> posts) {
        LocalDateTime time = LocalDateTime.now();

        for (var post : posts) {
            post.setPublished(true);
            post.setPublishedAt(time);
        }

        postRepository.saveAll(posts);
    }
}
