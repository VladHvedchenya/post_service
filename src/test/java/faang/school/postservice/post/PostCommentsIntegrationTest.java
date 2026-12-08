package faang.school.postservice.post;

import com.fasterxml.jackson.databind.ObjectMapper;
import faang.school.postservice.config.context.UserContext;
import faang.school.postservice.config.context.UserHeaderFilter;
import faang.school.postservice.config.pool.ThreadPoolConfig;
import faang.school.postservice.controller.comment.CommentController;
import faang.school.postservice.model.Post;
import faang.school.postservice.repository.PostRepository;
import faang.school.postservice.service.comment.CommentService;
import faang.school.postservice.service.post.PostService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Testcontainers
@SpringBootTest(classes = PostCommentsIntegrationTest.TestConfig.class)
@AutoConfigureMockMvc
class PostCommentsIntegrationTest {
    private static final String COMMENTS = "/api/v1/posts/{postId}/comments";
    private static final String COMMENT_BY_ID = COMMENTS + "/{commentId}";

    @Container
    private static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:13.6");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PostService postService;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Test
    void shouldCreateListUpdateAndDeleteComments() throws Exception {
        long postId = postService.create(1L, "Post").id();
        long first = createComment(postId, 2L, "First comment");
        long second = createComment(postId, 3L, "Second comment");

        mockMvc.perform(get(COMMENTS, postId).param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(second))
                .andExpect(jsonPath("$.hasNext").value(true));
        mockMvc.perform(get(COMMENTS, postId).param("page", "1").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(first))
                .andExpect(jsonPath("$.hasNext").value(false));

        mockMvc.perform(patch(COMMENT_BY_ID, postId, first)
                        .header("x-user-id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Forbidden edit\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete(COMMENT_BY_ID, postId, first).header("x-user-id", "1"))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch(COMMENT_BY_ID, postId, first)
                        .header("x-user-id", "2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Edited comment\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("Edited comment"));
        mockMvc.perform(get(COMMENT_BY_ID, postId, first))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("Edited comment"));

        mockMvc.perform(delete(COMMENT_BY_ID, postId, first).header("x-user-id", "2"))
                .andExpect(status().isNoContent());
        mockMvc.perform(get(COMMENT_BY_ID, postId, first))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete(COMMENT_BY_ID, postId, first).header("x-user-id", "2"))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldRejectInvalidRequestsAndHideCommentsOnDeletedPosts() throws Exception {
        long postId = postService.create(1L, "Post").id();
        long otherPostId = postService.create(1L, "Other post").id();
        long commentId = createComment(postId, 2L, "Comment");
        mockMvc.perform(get(COMMENT_BY_ID, otherPostId, commentId))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(COMMENTS, postId).param("size", "51"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(COMMENTS, postId)
                        .header("x-user-id", "2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\" \"}"))
                .andExpect(status().isBadRequest());

        postService.delete(postId, 1L);
        mockMvc.perform(get(COMMENTS, postId)).andExpect(status().isNotFound());
        mockMvc.perform(post(COMMENTS, postId)
                        .header("x-user-id", "2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Hidden post\"}"))
                .andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @CsvSource({"-1, 20", "0, 0", "2147483647, 2"})
    void shouldRejectInvalidPagination(String page, String size) throws Exception {
        mockMvc.perform(get(COMMENTS, 1L).param("page", page).param("size", size))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldRejectNonPositiveCommentId() throws Exception {
        mockMvc.perform(get(COMMENT_BY_ID, 1L, 0L))
                .andExpect(status().isBadRequest());
    }

    private long createComment(long postId, long authorId, String content) throws Exception {
        String body = objectMapper.writeValueAsString(java.util.Map.of("content", content));
        String response = mockMvc.perform(post(COMMENTS, postId)
                        .header("x-user-id", authorId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.postId").value(postId))
                .andExpect(jsonPath("$.authorId").value(authorId))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).get("id").asLong();
    }

    @Configuration
    @EnableAutoConfiguration(exclude = {RedisAutoConfiguration.class, RedisRepositoriesAutoConfiguration.class})
    @EntityScan(basePackageClasses = Post.class)
    @EnableJpaRepositories(basePackageClasses = PostRepository.class)
    @Import({
            PostService.class, CommentService.class,
            CommentController.class, ThreadPoolConfig.class, UserContext.class, UserHeaderFilter.class
    })
    static class TestConfig {
    }
}
