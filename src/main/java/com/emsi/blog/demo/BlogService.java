package com.emsi.blog.demo;

import com.emsi.blog.config.JwtService;
import com.emsi.blog.dto.BlogDTO;
import com.emsi.blog.dto.CommentDTO;
import com.emsi.blog.dto.LikeDTO;
import com.emsi.blog.dto.UpdatedUserDTO;
import com.emsi.blog.dto.UserDTO;
import com.emsi.blog.user.*;

import lombok.RequiredArgsConstructor;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class BlogService {
    private final BlogRepository blogRepository;
    private final LikeRepository likeRepository;
    private final CommentRepository commentRepository;
    private final JwtService jwtService;
    private final UserRepository userRepository;

    // ---------- posts ----------

    @Caching(evict = {
        @CacheEvict(value = "blogs", allEntries = true),
        @CacheEvict(value = "myBlogs", allEntries = true)
    })
    @Transactional
    public BlogDTO createBlog(String content, String token) {
        User user = getUserFromToken(token);
        Blog blog = Blog.builder()
                .content(requireText(content, "Post"))
                .numberLikes(0)
                .numberComments(0)
                .user(user)
                .build();
        return toBlogDTO(blogRepository.save(blog));
    }

    @Cacheable("blogs")
    @Transactional(readOnly = true)
    public List<BlogDTO> getAllBlogs() {
        return blogRepository.findAllByOrderByIdDesc().stream()
                .map(this::toBlogDTO)
                .collect(Collectors.toList());
    }

    @Cacheable(value = "blog", key = "#publicId")
    @Transactional(readOnly = true)
    public BlogDTO getBlogByPublicId(String publicId) {
        return toBlogDTO(findBlogByPublicId(publicId));
    }

    @Transactional(readOnly = true)
    public BlogDTO getBlogById(Long blogId) {
        return toBlogDTO(blogRepository.findById(blogId)
                .orElseThrow(() -> new RuntimeException("Blog not found")));
    }

    @Cacheable(value = "myBlogs", key = "#token")
    @Transactional(readOnly = true)
    public List<BlogDTO> getMyBlogs(String token) {
        User user = getUserFromToken(token);
        return blogRepository.findAllByUserOrderByIdDesc(user).stream()
                .map(this::toBlogDTO)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<BlogDTO> getBlogsByUserId(Integer userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));
        return blogRepository.findAllByUserOrderByIdDesc(user).stream()
                .map(this::toBlogDTO)
                .collect(Collectors.toList());
    }

    @Caching(evict = {
        @CacheEvict(value = "blog", key = "#publicId"),
        @CacheEvict(value = "blogs", allEntries = true),
        @CacheEvict(value = "myBlogs", allEntries = true)
    })
    @Transactional
    public BlogDTO updateBlogByPublicId(String publicId, String content, String token) {
        User user = getUserFromToken(token);
        Blog blog = findBlogByPublicId(publicId);
        requireOwner(blog.getUser(), user, "update this blog");
        blog.setContent(requireText(content, "Post"));
        return toBlogDTO(blogRepository.save(blog));
    }

    @Caching(evict = {
        @CacheEvict(value = "blog", key = "#publicId"),
        @CacheEvict(value = "blogs", allEntries = true),
        @CacheEvict(value = "myBlogs", allEntries = true),
        @CacheEvict(value = "comments", key = "#publicId"),
        @CacheEvict(value = "likes", key = "#publicId")
    })
    @Transactional
    public void deleteBlogByPublicId(String publicId, String token) {
        User user = getUserFromToken(token);
        Blog blog = findBlogByPublicId(publicId);
        requireOwner(blog.getUser(), user, "delete this blog");
        blogRepository.delete(blog);
    }

    // ---------- likes ----------

    @Caching(evict = {
        @CacheEvict(value = "blog", key = "#publicId"),
        @CacheEvict(value = "blogs", allEntries = true),
        @CacheEvict(value = "myBlogs", allEntries = true),
        @CacheEvict(value = "likes", key = "#publicId")
    })
    @Transactional
    public Like likeBlogByPublicId(String publicId, String token) {
        User user = getUserFromToken(token);
        Blog blog = findBlogByPublicId(publicId);
        if (likeRepository.existsByBlogAndUser(blog, user)) {
            throw new RuntimeException("User has already liked this post");
        }
        Like like = Like.builder().blog(blog).user(user).build();
        blog.setNumberLikes(blog.getNumberLikes() + 1);
        blogRepository.save(blog);
        return likeRepository.save(like);
    }

    @Caching(evict = {
        @CacheEvict(value = "blog", key = "#publicId"),
        @CacheEvict(value = "blogs", allEntries = true),
        @CacheEvict(value = "myBlogs", allEntries = true),
        @CacheEvict(value = "likes", key = "#publicId")
    })
    @Transactional
    public void unlikeBlogByPublicId(String publicId, String token) {
        User user = getUserFromToken(token);
        Blog blog = findBlogByPublicId(publicId);
        Like like = likeRepository.findByBlogAndUser(blog, user)
                .orElseThrow(() -> new RuntimeException("Like not found"));
        likeRepository.delete(like);
        blog.setNumberLikes(Math.max(0, blog.getNumberLikes() - 1));
        blogRepository.save(blog);
    }

    @Cacheable(value = "likes", key = "#publicId")
    @Transactional(readOnly = true)
    public List<LikeDTO> getLikesByPublicId(String publicId) {
        return toLikeDTOs(findBlogByPublicId(publicId).getLikes());
    }

    @Transactional(readOnly = true)
    public List<LikeDTO> getLikes(Long blogId) {
        return toLikeDTOs(blogRepository.findById(blogId)
                .orElseThrow(() -> new RuntimeException("Blog not found")).getLikes());
    }

    // ---------- comments ----------

    @Caching(evict = {
        @CacheEvict(value = "blog", key = "#publicId"),
        @CacheEvict(value = "blogs", allEntries = true),
        @CacheEvict(value = "myBlogs", allEntries = true),
        @CacheEvict(value = "comments", key = "#publicId")
    })
    @Transactional
    public CommentDTO commentOnBlogByPublicId(String publicId, String content, String token) {
        User user = getUserFromToken(token);
        Blog blog = findBlogByPublicId(publicId);
        Comment comment = Comment.builder()
                .blog(blog)
                .user(user)
                .content(requireText(content, "Comment"))
                .build();
        blog.setNumberComments(blog.getNumberComments() + 1);
        blogRepository.save(blog);
        return toCommentDTO(commentRepository.save(comment));
    }

    @Caching(evict = {
        @CacheEvict(value = "blog", key = "#publicId"),
        @CacheEvict(value = "blogs", allEntries = true),
        @CacheEvict(value = "myBlogs", allEntries = true),
        @CacheEvict(value = "comments", key = "#publicId")
    })
    @Transactional
    public void deleteComment(String publicId, Long commentId, String token) {
        User user = getUserFromToken(token);
        Blog blog = findBlogByPublicId(publicId);
        Comment comment = commentRepository.findById(commentId)
                .filter(c -> c.getBlog() != null && Objects.equals(c.getBlog().getId(), blog.getId()))
                .orElseThrow(() -> new RuntimeException("Comment not found"));
        // the comment's author or the post's author may delete it
        boolean allowed = sameUser(comment.getUser(), user) || sameUser(blog.getUser(), user);
        if (!allowed) {
            throw new RuntimeException("You are not authorized to delete this comment");
        }
        blog.getComments().remove(comment);
        commentRepository.delete(comment);
        blog.setNumberComments(Math.max(0, blog.getNumberComments() - 1));
        blogRepository.save(blog);
    }

    @Cacheable(value = "comments", key = "#publicId")
    @Transactional(readOnly = true)
    public List<CommentDTO> getCommentsByPublicId(String publicId) {
        return toCommentDTOs(findBlogByPublicId(publicId).getComments());
    }

    @Transactional(readOnly = true)
    public List<CommentDTO> getComments(Long blogId) {
        return toCommentDTOs(blogRepository.findById(blogId)
                .orElseThrow(() -> new RuntimeException("Blog not found")).getComments());
    }

    // ---------- profile ----------

    @Cacheable(value = "userProfile", key = "#token")
    @Transactional(readOnly = true)
    public UserDTO getUserProfile(String token) {
        return toUserDTO(getUserFromToken(token));
    }

    @Caching(evict = {
        @CacheEvict(value = "userProfile", allEntries = true),
        @CacheEvict(value = "blogs", allEntries = true),
        @CacheEvict(value = "blog", allEntries = true),
        @CacheEvict(value = "myBlogs", allEntries = true),
        @CacheEvict(value = "comments", allEntries = true),
        @CacheEvict(value = "likes", allEntries = true)
    })
    @Transactional
    public UpdatedUserDTO updateUserProfile(UserDTO userDTO, String token) {
        User user = getUserFromToken(token);
        if (userDTO.getFirstName() != null && !userDTO.getFirstName().isBlank()) {
            user.setFirstName(userDTO.getFirstName().trim());
        }
        if (userDTO.getLastName() != null && !userDTO.getLastName().isBlank()) {
            user.setLastName(userDTO.getLastName().trim());
        }
        if (userDTO.getEmail() != null && !userDTO.getEmail().isBlank()
                && !userDTO.getEmail().equalsIgnoreCase(user.getEmail())) {
            String email = userDTO.getEmail().trim();
            if (userRepository.findByEmail(email).isPresent()) {
                throw new RuntimeException("Email already registered");
            }
            user.setEmail(email);
        }
        userRepository.save(user);

        String jwtToken = jwtService.generateToken(user);
        return new UpdatedUserDTO(user.getFirstName(), user.getLastName(), user.getEmail(), jwtToken);
    }

    // ---------- mapping helpers ----------

    private BlogDTO toBlogDTO(Blog blog) {
        User author = blog.getUser();
        return BlogDTO.builder()
                .publicId(blog.getPublicId())
                .content(blog.getContent())
                .firstName(author != null ? author.getFirstName() : null)
                .lastName(author != null ? author.getLastName() : null)
                .authorId(author != null ? author.getId() : null)
                .authorPictureUrl(author != null ? author.getProfilePictureUrl() : null)
                .createdAt(blog.getCreatedAt())
                .numberLikes(blog.getNumberLikes())
                .numberComments(blog.getNumberComments())
                .comments(toCommentDTOs(blog.getComments()))
                .likes(toLikeDTOs(blog.getLikes()))
                .build();
    }

    private List<CommentDTO> toCommentDTOs(List<Comment> comments) {
        if (comments == null) {
            return Collections.emptyList();
        }
        return comments.stream().map(this::toCommentDTO).collect(Collectors.toList());
    }

    private CommentDTO toCommentDTO(Comment comment) {
        User author = comment.getUser();
        return CommentDTO.builder()
                .id(comment.getId())
                .content(comment.getContent())
                .firstName(author != null ? author.getFirstName() : null)
                .lastName(author != null ? author.getLastName() : null)
                .authorId(author != null ? author.getId() : null)
                .authorPictureUrl(author != null ? author.getProfilePictureUrl() : null)
                .createdAt(comment.getCreatedAt())
                .build();
    }

    private List<LikeDTO> toLikeDTOs(List<Like> likes) {
        if (likes == null) {
            return Collections.emptyList();
        }
        return likes.stream().map(this::toLikeDTO).collect(Collectors.toList());
    }

    public LikeDTO toLikeDTO(Like like) {
        User u = like.getUser();
        return new LikeDTO(u.getId(), u.getFirstName(), u.getLastName());
    }

    private UserDTO toUserDTO(User user) {
        return new UserDTO(user.getId(), user.getFirstName(), user.getLastName(),
                user.getEmail(), user.getProfilePictureUrl());
    }

    private User getUserFromToken(String token) {
        String email = jwtService.extractUsername(token);
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("User not found"));
    }

    private Blog findBlogByPublicId(String publicId) {
        return blogRepository.findByPublicId(publicId)
                .orElseThrow(() -> new RuntimeException("Blog not found"));
    }

    private static boolean sameUser(User a, User b) {
        return a != null && b != null && Objects.equals(a.getId(), b.getId());
    }

    private static void requireOwner(User owner, User user, String action) {
        if (!sameUser(owner, user)) {
            throw new RuntimeException("You are not authorized to " + action);
        }
    }

    /** Request bodies arrive as raw text; also unwrap a JSON string sent by Swagger. */
    private static String requireText(String raw, String what) {
        String text = raw == null ? "" : raw.trim();
        if (text.length() >= 2 && text.startsWith("\"") && text.endsWith("\"")) {
            text = text.substring(1, text.length() - 1)
                    .replace("\\n", "\n").replace("\\\"", "\"").trim();
        }
        if (text.isEmpty()) {
            throw new IllegalArgumentException(what + " cannot be empty");
        }
        if (text.length() > 5000) {
            throw new IllegalArgumentException(what + " is too long (max 5000 characters)");
        }
        return text;
    }
}
