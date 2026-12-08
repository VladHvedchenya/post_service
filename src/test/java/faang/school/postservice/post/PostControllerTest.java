package faang.school.postservice.post;

import com.fasterxml.jackson.databind.ObjectMapper;
import faang.school.postservice.config.context.UserContext;
import faang.school.postservice.config.context.UserHeaderFilter;
import faang.school.postservice.controller.post.PostController;
import faang.school.postservice.dto.post.PostContentRequest;
import faang.school.postservice.dto.post.PostResponse;
import faang.school.postservice.service.post.PostService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class PostControllerTest {
    @Mock
    private PostService postService;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new PostController(postService))
                .addFilters(new UserHeaderFilter(new UserContext()))
                .build();
    }

    @Test
    void shouldCreatePostUsingAuthorFromHeader() throws Exception {
        when(postService.create(1L, "New post"))
                .thenReturn(new PostResponse(105L, "New post", 1L, null, true));

        mockMvc.perform(post("/api/v1/posts")
                        .header("x-user-id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"New post\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(105))
                .andExpect(jsonPath("$.authorId").value(1))
                .andExpect(jsonPath("$.content").value("New post"))
                .andExpect(jsonPath("$.published").value(true));

        verify(postService).create(1L, "New post");
    }

    @ParameterizedTest
    @NullSource
    @EmptySource
    @ValueSource(strings = {" ", "\t"})
    void shouldRejectBlankContent(String content) throws Exception {
        assertInvalidRequest(new PostContentRequest(content, null));
    }

    @Test
    void shouldRejectContentLongerThanDatabaseLimit() throws Exception {
        assertInvalidRequest(new PostContentRequest("a".repeat(4097), null));
    }

    @Test
    void shouldAcceptMaximumContentLength() throws Exception {
        PostContentRequest request = new PostContentRequest("a".repeat(4096), null);
        when(postService.create(1L, request.content()))
                .thenReturn(new PostResponse(105L, request.content(), 1L, null, true));

        mockMvc.perform(post("/api/v1/posts")
                        .header("x-user-id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.published").value(true));
    }

    @ParameterizedTest
    @ValueSource(longs = {17L, 0L, -1L})
    void shouldRejectProjectId(Long projectId) throws Exception {
        assertInvalidRequest(new PostContentRequest("New post", projectId));
    }

    @Test
    void shouldRequireAuthorHeader() throws Exception {
        mockMvc.perform(post("/api/v1/posts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"New post\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(postService);
    }

    @ParameterizedTest
    @EmptySource
    @ValueSource(strings = {"abc", "0", "-1", "9223372036854775808"})
    void shouldRejectInvalidAuthorHeader(String authorId) throws Exception {
        mockMvc.perform(post("/api/v1/posts")
                        .header("x-user-id", authorId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"New post\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(postService);
    }

    @Test
    void shouldReadPublishedPostWithoutAuthorHeader() throws Exception {
        when(postService.findById(105L))
                .thenReturn(new PostResponse(105L, "New post", 1L, null, true));

        mockMvc.perform(get("/api/v1/posts/{id}", 105L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("New post"));
    }

    @Test
    void shouldUpdatePostUsingAuthorHeader() throws Exception {
        when(postService.update(105L, 1L, "Edited post"))
                .thenReturn(new PostResponse(105L, "Edited post", 1L, null, true));

        mockMvc.perform(patch("/api/v1/posts/{id}", 105L)
                        .header("x-user-id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Edited post\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("Edited post"));
    }

    @Test
    void shouldRejectBlankUpdate() throws Exception {
        mockMvc.perform(patch("/api/v1/posts/{id}", 105L)
                        .header("x-user-id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\" \"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(postService);
    }

    @Test
    void shouldRejectProjectIdOnUpdate() throws Exception {
        mockMvc.perform(patch("/api/v1/posts/{id}", 105L)
                        .header("x-user-id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Edited post\",\"projectId\":17}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(postService);
    }

    @Test
    void shouldDeletePostUsingAuthorHeader() throws Exception {
        mockMvc.perform(delete("/api/v1/posts/{id}", 105L).header("x-user-id", "1"))
                .andExpect(status().isNoContent());
        verify(postService).delete(105L, 1L);
    }

    private void assertInvalidRequest(PostContentRequest request) throws Exception {
        mockMvc.perform(post("/api/v1/posts")
                        .header("x-user-id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(postService);
    }
}
