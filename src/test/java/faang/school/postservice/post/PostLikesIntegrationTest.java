package faang.school.postservice.post;

import faang.school.postservice.config.context.UserContext;
import faang.school.postservice.config.context.UserHeaderFilter;
import faang.school.postservice.config.pool.ThreadPoolConfig;
import faang.school.postservice.controller.like.LikeController;
import faang.school.postservice.model.Post;
import faang.school.postservice.repository.PostRepository;
import faang.school.postservice.service.like.LikeService;
import faang.school.postservice.service.post.PostService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisRepositoriesAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Testcontainers
@SpringBootTest(classes = PostLikesIntegrationTest.TestConfig.class)
@AutoConfigureMockMvc
class PostLikesIntegrationTest {
    private static final String MY_LIKE = "/api/v1/posts/{postId}/likes/me";
    private static final String LIKE_COUNT = "/api/v1/posts/{postId}/likes/count";

    @Container
    private static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:13.6");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PostService postService;

    @Autowired
    private LikeService likeService;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Test
    void shouldAddAndRemoveOnlyCurrentUsersPostLike() throws Exception {
        long postId = postService.create(1L, "Post").id();

        mockMvc.perform(put(MY_LIKE, postId).header("x-user-id", "0"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put(MY_LIKE, postId).header("x-user-id", "2"))
                .andExpect(status().isNoContent());
        mockMvc.perform(put(MY_LIKE, postId).header("x-user-id", "2"))
                .andExpect(status().isNoContent());
        mockMvc.perform(put(MY_LIKE, postId).header("x-user-id", "3"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get(LIKE_COUNT, postId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.likeCount").value(2));

        mockMvc.perform(delete(MY_LIKE, postId).header("x-user-id", "2"))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete(MY_LIKE, postId).header("x-user-id", "2"))
                .andExpect(status().isNoContent());
        mockMvc.perform(get(LIKE_COUNT, postId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.likeCount").value(1));
    }

    @Test
    void shouldKeepOneLikeDuringConcurrentRequests() throws Exception {
        long postId = postService.create(1L, "Post").id();
        var executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Runnable addLike = () -> {
                ready.countDown();
                try {
                    if (!start.await(5, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Timed out waiting to start the requests");
                    }
                    likeService.add(postId, 2L);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(exception);
                }
            };
            var first = executor.submit(addLike);
            var second = executor.submit(addLike);
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            first.get(5, TimeUnit.SECONDS);
            second.get(5, TimeUnit.SECONDS);
            assertThat(likeService.count(postId)).isEqualTo(1);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldRejectInvalidPostIdAndHideLikesOnDeletedPost() throws Exception {
        long postId = postService.create(1L, "Post").id();

        mockMvc.perform(get(LIKE_COUNT, 0)).andExpect(status().isBadRequest());
        mockMvc.perform(put(MY_LIKE, postId).header("x-user-id", "2"))
                .andExpect(status().isNoContent());

        postService.delete(postId, 1L);
        mockMvc.perform(get(LIKE_COUNT, postId)).andExpect(status().isNotFound());
        mockMvc.perform(put(MY_LIKE, postId).header("x-user-id", "2"))
                .andExpect(status().isNotFound());
    }

    @Configuration
    @EnableAutoConfiguration(exclude = {RedisAutoConfiguration.class, RedisRepositoriesAutoConfiguration.class})
    @EntityScan(basePackageClasses = Post.class)
    @EnableJpaRepositories(basePackageClasses = PostRepository.class)
    @Import({
            PostService.class, LikeService.class, LikeController.class, ThreadPoolConfig.class, UserContext.class, UserHeaderFilter.class
    })
    static class TestConfig {
    }
}
