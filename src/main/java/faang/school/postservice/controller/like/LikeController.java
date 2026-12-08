package faang.school.postservice.controller.like;

import faang.school.postservice.dto.like.LikeCountResponse;
import faang.school.postservice.service.like.LikeService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/posts/{postId}/likes")
public class LikeController {
    private final LikeService likeService;

    @PutMapping("/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void add(@PathVariable long postId, @RequestHeader("x-user-id") long userId) {
        likeService.add(postId, userId);
    }

    @DeleteMapping("/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@PathVariable long postId, @RequestHeader("x-user-id") long userId) {
        likeService.remove(postId, userId);
    }

    @GetMapping("/count")
    public LikeCountResponse count(@PathVariable long postId) {
        return new LikeCountResponse(likeService.count(postId));
    }
}
