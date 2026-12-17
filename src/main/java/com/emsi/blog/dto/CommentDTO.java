package com.emsi.blog.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CommentDTO {
    private Long id;
    private String content;
    private String firstName;
    private String lastName;
    private Integer authorId;
    private String authorPictureUrl;
    private Instant createdAt;
}
