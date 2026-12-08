package faang.school.postservice.post;

import com.fasterxml.jackson.databind.ObjectMapper;
import faang.school.postservice.config.pool.ThreadPoolConfig;
import faang.school.postservice.controller.post.PostController;
import faang.school.postservice.dto.event.PostCreatedEvent;
import faang.school.postservice.dto.post.PostResponse;
import faang.school.postservice.listener.PostCreatedNotificationListener;
import faang.school.postservice.model.Post;
import faang.school.postservice.publisher.PostCreatedEventPublisher;
import faang.school.postservice.repository.PostRepository;
import faang.school.postservice.service.post.PostService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisRepositoriesAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.autoconfigure.liquibase.LiquibaseAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Testcontainers
@SpringBootTest(
        classes = PostCreationNotificationIntegrationTest.TestConfig.class,
        properties = "spring.jpa.hibernate.ddl-auto=create-drop"
)
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class PostCreationNotificationIntegrationTest {
    @Container
    private static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:13.6");

    @Autowired
    private PostService postService;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PostRepository postRepository;

    @Autowired
    private PostCreatedEventPublisher publisher;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private ApplicationEventPublisher applicationEventPublisher;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @BeforeEach
    void setUp() {
        reset(publisher);
        postRepository.deleteAll();
    }

    @Test
    void shouldPublishOnlyAfterPostTransactionCommits() {
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);

        PostResponse response = transaction.execute(status -> {
            PostResponse created = postService.create(1L, "Created post");
            assertThat(postRepository.findById(created.id())).isPresent();
            verifyNoInteractions(publisher);
            return created;
        });

        assertThat(response).isNotNull();
        assertThat(postRepository.findById(response.id())).hasValueSatisfying(post -> {
            assertThat(post.isPublished()).isTrue();
            assertThat(post.getPublishedAt()).isNotNull();
            assertThat(post.getProjectId()).isNull();
        });
        ArgumentCaptor<PostCreatedEvent> eventCaptor = ArgumentCaptor.forClass(PostCreatedEvent.class);
        verify(publisher).publish(eventCaptor.capture());
        assertThat(eventCaptor.getValue()).isEqualTo(new PostCreatedEvent(response.id(), 1L, null));
    }

    @Test
    void shouldNotPublishOrKeepPostAfterRollback() {
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);

        PostResponse response = transaction.execute(status -> {
            PostResponse created = postService.create(1L, "Rolled back post");
            status.setRollbackOnly();
            return created;
        });

        assertThat(response).isNotNull();
        assertThat(postRepository.findById(response.id())).isEmpty();
        verifyNoInteractions(publisher);
    }

    @Test
    void shouldNotPublishIfSavingPostFails() {
        assertThatThrownBy(() -> postService.create(1L, null))
                .isInstanceOf(RuntimeException.class);

        assertThat(postRepository.count()).isZero();
        verifyNoInteractions(publisher);
    }

    @Test
    void shouldKeepCommittedPostWhenRedisPublicationFails() {
        doThrow(new RedisConnectionFailureException("Redis unavailable"))
                .when(publisher).publish(any(PostCreatedEvent.class));

        PostResponse response = postService.create(1L, "Committed post");

        assertThat(postRepository.findById(response.id())).isPresent();
        verify(publisher).publish(new PostCreatedEvent(response.id(), 1L, null));
    }

    @Test
    void shouldNotPublishEventOutsideTransaction() {
        applicationEventPublisher.publishEvent(new PostCreatedEvent(12345L, 1L, null));

        verifyNoInteractions(publisher);
    }

    @Test
    void shouldReadUpdateAndSoftDeletePublishedPost() throws Exception {
        String response = mockMvc.perform(post("/api/v1/posts")
                        .header("x-user-id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"New post\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.published").value(true))
                .andReturn().getResponse().getContentAsString();
        long id = objectMapper.readTree(response).get("id").asLong();
        var publishedAt = postRepository.findById(id).orElseThrow().getPublishedAt();

        mockMvc.perform(get("/api/v1/posts/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("New post"));
        mockMvc.perform(get("/api/v1/posts/{id}", 0))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch("/api/v1/posts/{id}", id)
                        .header("x-user-id", "2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Forbidden edit\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/posts/{id}", id).header("x-user-id", "2"))
                .andExpect(status().isForbidden());
        assertThat(postRepository.findById(id).orElseThrow().getContent()).isEqualTo("New post");

        mockMvc.perform(patch("/api/v1/posts/{id}", id)
                        .header("x-user-id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Edited post\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("Edited post"));
        assertThat(postRepository.findById(id)).hasValueSatisfying(post -> {
            assertThat(post.getContent()).isEqualTo("Edited post");
            assertThat(post.getPublishedAt()).isEqualTo(publishedAt);
        });

        mockMvc.perform(delete("/api/v1/posts/{id}", id).header("x-user-id", "1"))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/posts/{id}", id))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/posts/{id}", id).header("x-user-id", "1"))
                .andExpect(status().isNotFound());
        assertThat(postRepository.findById(id)).hasValueSatisfying(post ->
                assertThat(post.isDeleted()).isTrue());
    }

    @Configuration
    @EnableAutoConfiguration(exclude = {
            RedisAutoConfiguration.class,
            RedisRepositoriesAutoConfiguration.class,
            LiquibaseAutoConfiguration.class
    })
    @EntityScan(basePackageClasses = Post.class)
    @EnableJpaRepositories(basePackageClasses = PostRepository.class)
    @Import({PostController.class, PostService.class, PostCreatedNotificationListener.class, ThreadPoolConfig.class})
    static class TestConfig {
        @Bean
        PostCreatedEventPublisher postCreatedEventPublisher() {
            return mock(PostCreatedEventPublisher.class);
        }
    }
}
