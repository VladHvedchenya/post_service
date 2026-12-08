package faang.school.postservice.post;

import faang.school.postservice.dto.event.PostCreatedEvent;
import faang.school.postservice.dto.post.PostResponse;
import faang.school.postservice.exception.DataValidationException;
import faang.school.postservice.model.Post;
import faang.school.postservice.repository.PostRepository;
import faang.school.postservice.service.post.PostService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.concurrent.ExecutorService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PostCreationServiceTest {
    @Mock
    private PostRepository postRepository;

    @Mock
    private ApplicationEventPublisher applicationEventPublisher;

    @Mock
    private ExecutorService executorService;

    private PostService postService;

    @BeforeEach
    void setUp() {
        postService = new PostService(postRepository, applicationEventPublisher, executorService, 1000);
    }

    @Test
    void shouldPublishPersonalPostForCurrentAuthor() {
        when(postRepository.save(any(Post.class))).thenAnswer(invocation -> {
            Post post = invocation.getArgument(0);
            post.setId(105L);
            return post;
        });

        PostResponse response = postService.create(1L, "New post");

        assertThat(response).isEqualTo(new PostResponse(105L, "New post", 1L, null, true));
        ArgumentCaptor<Post> postCaptor = ArgumentCaptor.forClass(Post.class);
        verify(postRepository).save(postCaptor.capture());
        verify(applicationEventPublisher).publishEvent(new PostCreatedEvent(105L, 1L, null));
        Post savedPost = postCaptor.getValue();
        assertThat(savedPost.isPublished()).isTrue();
        assertThat(savedPost.getPublishedAt()).isNotNull();
        assertThat(savedPost.getProjectId()).isNull();
        assertThat(savedPost.isDeleted()).isFalse();
        assertThat(savedPost.getScheduledAt()).isNull();
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L})
    void shouldRejectInvalidAuthor(long authorId) {
        assertThatThrownBy(() -> postService.create(authorId, "New post"))
                .isInstanceOf(DataValidationException.class);
        verifyNoInteractions(postRepository);
        verifyNoInteractions(applicationEventPublisher);
    }

    @Test
    void shouldPropagatePersistenceFailure() {
        RuntimeException failure = new RuntimeException("Database unavailable");
        when(postRepository.save(any(Post.class))).thenThrow(failure);

        assertThatThrownBy(() -> postService.create(1L, "New post"))
                .isSameAs(failure);
        verifyNoInteractions(applicationEventPublisher);
    }
}
