package com.emsi.blog.demo;

import lombok.RequiredArgsConstructor;

// import org.hibernate.sql.Update;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.bind.annotation.ExceptionHandler;

// import com.emsi.blog.auth.AuthenticationResponse;
import com.emsi.blog.dto.BlogDTO;
import com.emsi.blog.dto.CommentDTO;
import com.emsi.blog.dto.LikeDTO;
import com.emsi.blog.dto.UpdatedUserDTO;
import com.emsi.blog.dto.UserDTO;
import com.emsi.blog.user.Like;
// import com.emsi.blog.user.UserRepository;

import jakarta.servlet.http.HttpServletRequest;

import java.util.List;
import java.util.regex.Pattern;


@RestController
@RequestMapping("/api/blogs")
@RequiredArgsConstructor
public class BlogController {
    private final BlogService blogService;
    // private final UserRepository userRepository;

    @PostMapping
    public ResponseEntity<BlogDTO> createBlog(@RequestBody String content, HttpServletRequest request) {
        String token = extractToken(request);
        BlogDTO blogDTO = blogService.createBlog(content, token);
        return ResponseEntity.ok(blogDTO);
    }

    @PutMapping("/{publicId}")
    public ResponseEntity<BlogDTO> updateBlog(@PathVariable("publicId") String publicId, @RequestBody String content, HttpServletRequest request) {
        String token = extractToken(request);
        BlogDTO blogDTO = blogService.updateBlogByPublicId(publicId, content, token);
        return ResponseEntity.ok(blogDTO);
    }

    @DeleteMapping("/{publicId}")
    public ResponseEntity<Void> deleteBlog(@PathVariable("publicId") String publicId, HttpServletRequest request) {
        String token = extractToken(request);
        blogService.deleteBlogByPublicId(publicId, token);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{publicId}/like")
    public ResponseEntity<LikeDTO> likeBlog(@PathVariable("publicId") String publicId, HttpServletRequest request) {
        String token = extractToken(request);
        Like like = blogService.likeBlogByPublicId(publicId, token);
        return ResponseEntity.ok(blogService.toLikeDTO(like));
    }

    @DeleteMapping("/{publicId}/like")
    public ResponseEntity<Void> unlikeBlog(@PathVariable("publicId") String publicId, HttpServletRequest request) {
        String token = extractToken(request);
        blogService.unlikeBlogByPublicId(publicId, token);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{publicId}/comment")
    public ResponseEntity<CommentDTO> commentOnBlog(@PathVariable("publicId") String publicId, @RequestBody String content, HttpServletRequest request) {
        String token = extractToken(request);
        return ResponseEntity.ok(blogService.commentOnBlogByPublicId(publicId, content, token));
    }

    @DeleteMapping("/{publicId}/comments/{commentId}")
    public ResponseEntity<Void> deleteComment(@PathVariable("publicId") String publicId,
                                              @PathVariable("commentId") Long commentId,
                                              HttpServletRequest request) {
        String token = extractToken(request);
        blogService.deleteComment(publicId, commentId, token);
        return ResponseEntity.noContent().build();
    }

    @GetMapping
    public ResponseEntity<List<BlogDTO>> getAllBlogs() {
        List<BlogDTO> blogs = blogService.getAllBlogs();
        return ResponseEntity.ok(blogs);
    }

    @GetMapping("/{publicId}")
    public ResponseEntity<BlogDTO> getBlogByPublicId(@PathVariable("publicId") String publicId) {
        BlogDTO blog = blogService.getBlogByPublicId(publicId);
        return ResponseEntity.ok(blog);
    }

    // changed: accept string identifier (numeric id or publicId)
    @GetMapping("/{id}/comments")
    public ResponseEntity<List<CommentDTO>> getComments(@PathVariable String id) {
        List<CommentDTO> comments;
        if (isNumeric(id)) {
            comments = blogService.getComments(Long.parseLong(id));
        } else {
            comments = blogService.getCommentsByPublicId(id);
        }
        return ResponseEntity.ok(comments);
    }

    // changed: accept string identifier (numeric id or publicId)
    @GetMapping("/{id}/likes")
    public ResponseEntity<List<LikeDTO>> getLikes(@PathVariable String id) {
        List<LikeDTO> likes;
        if (isNumeric(id)) {
            likes = blogService.getLikes(Long.parseLong(id));
        } else {
            likes = blogService.getLikesByPublicId(id);
        }
        return ResponseEntity.ok(likes);
    }

    @GetMapping("/profile")
    public ResponseEntity<UserDTO> getUserProfile(HttpServletRequest request) {
        String token = extractToken(request);
        UserDTO userDTO = blogService.getUserProfile(token);
        return ResponseEntity.ok(userDTO);
    }

    @PutMapping("/profile")
    public ResponseEntity<UpdatedUserDTO> updateProfile(@RequestBody UserDTO userDTO, HttpServletRequest request) {
        String token = extractToken(request);
        UpdatedUserDTO updatedUser = blogService.updateUserProfile(userDTO, token);
        return ResponseEntity.ok(updatedUser);
    }

    @GetMapping("/{userId}/blog")
    public ResponseEntity<List<BlogDTO>> getBlogsByUserId(@PathVariable Integer userId) {
        List<BlogDTO> blogs = blogService.getBlogsByUserId(userId);
        return ResponseEntity.ok(blogs);
        
    }
    

    @GetMapping("/my-blogs")
    public ResponseEntity<List<BlogDTO>> getMyBlogs(HttpServletRequest request) {
        String token = extractToken(request);
        List<BlogDTO> myBlogs = blogService.getMyBlogs(token);
        return ResponseEntity.ok(myBlogs);
    }

    private String extractToken(HttpServletRequest request) {
        String bearerToken = request.getHeader("Authorization");
        if (bearerToken != null && bearerToken.startsWith("Bearer ")) {
            return bearerToken.substring(7);
        }
        throw new UnauthenticatedException("JWT Token is missing");
    }

    // helper to detect numeric id
    private static final Pattern NUMERIC = Pattern.compile("^\\d+$");
    private boolean isNumeric(String s) {
        return s != null && NUMERIC.matcher(s).matches();
    }
}

// package-private exception used to signal missing authentication
class UnauthenticatedException extends RuntimeException {
    public UnauthenticatedException(String message) {
        super(message);
    }
}

// Turn service errors into JSON responses with a useful status and message,
// instead of letting them fall through to /error (which shows up as a 401).
@RestControllerAdvice
class GlobalExceptionHandler {
    @ExceptionHandler(UnauthenticatedException.class)
    public ResponseEntity<java.util.Map<String, String>> handleUnauthenticated(UnauthenticatedException ex) {
        return error(HttpStatus.UNAUTHORIZED, "Please log in first");
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<java.util.Map<String, String>> handleBadRequest(IllegalArgumentException ex) {
        return error(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException.class)
    public ResponseEntity<java.util.Map<String, String>> handleUnreadable(Exception ex) {
        return error(HttpStatus.BAD_REQUEST, "Invalid request body");
    }

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<java.util.Map<String, String>> handleRuntime(RuntimeException ex) {
        String msg = ex.getMessage() == null ? "Unexpected error" : ex.getMessage();
        String lower = msg.toLowerCase();
        HttpStatus status;
        if (lower.contains("not found")) {
            status = HttpStatus.NOT_FOUND;
        } else if (lower.contains("not authorized")) {
            status = HttpStatus.FORBIDDEN;
        } else if (lower.contains("already")) {
            status = HttpStatus.CONFLICT;
        } else if (lower.contains("jwt") || lower.contains("token")) {
            status = HttpStatus.UNAUTHORIZED;
            msg = "Your session has expired, please log in again";
        } else {
            status = HttpStatus.BAD_REQUEST;
        }
        return error(status, msg);
    }

    private static ResponseEntity<java.util.Map<String, String>> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(java.util.Map.of("message", message));
    }
}
