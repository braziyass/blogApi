package com.emsi.blog.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

/**
 * Where uploaded images go: Cloudinary when CLOUDINARY_URL is set, otherwise S3.
 * Every file lives under a per-user prefix so users can only delete their own files.
 */
@Service
@RequiredArgsConstructor
public class StorageService {

    private final CloudinaryService cloudinary;
    private final S3Service s3;

    private static String userFolder(Integer userId) {
        return "blog/users/" + userId;
    }

    public String uploadPostImage(Integer userId, MultipartFile file) throws IOException {
        if (cloudinary.isEnabled()) {
            return cloudinary.upload(file, userFolder(userId) + "/posts");
        }
        return s3.uploadFile(file);
    }

    public String uploadProfilePicture(Integer userId, MultipartFile file) throws IOException {
        if (cloudinary.isEnabled()) {
            return cloudinary.upload(file, userFolder(userId) + "/profile");
        }
        return s3.uploadProfilePicture(userId, file);
    }

    /** True if the URL points to a file this user uploaded. */
    public boolean isOwnedBy(String url, Integer userId) {
        if (cloudinary.isEnabled()) {
            String publicId = cloudinary.publicIdFromUrl(url);
            return publicId != null && publicId.startsWith(userFolder(userId) + "/");
        }
        return url != null && url.contains("/profile-pictures/" + userId + "/");
    }

    public void deleteByUrl(String url) {
        if (url == null || url.isBlank()) {
            return;
        }
        if (cloudinary.isEnabled() && cloudinary.publicIdFromUrl(url) != null) {
            cloudinary.deleteByUrl(url);
        } else if (url.contains(".amazonaws.com/")) {
            s3.deleteFileByUrl(url);
        }
    }
}
