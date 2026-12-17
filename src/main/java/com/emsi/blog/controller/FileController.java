package com.emsi.blog.controller;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.emsi.blog.service.StorageService;
import com.emsi.blog.service.UserService;
import com.emsi.blog.user.User;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestController
@RequestMapping("/api/files")
@RequiredArgsConstructor
public class FileController {

    private static final long MAX_BYTES = 5L * 1024 * 1024;

    private final StorageService storage;
    private final UserService userService;

    /** Uploads an image to attach to a post; returns its URL. */
    @PostMapping("/upload")
    public ResponseEntity<Map<String, Object>> uploadFile(@RequestParam("file") MultipartFile file,
                                                          Authentication authentication) {
        String problem = validateImage(file);
        if (problem != null) {
            return error(HttpStatus.BAD_REQUEST, problem);
        }
        try {
            User user = currentUser(authentication);
            String url = storage.uploadPostImage(user.getId(), file);
            return ResponseEntity.ok(Map.of("url", url, "message", "File uploaded successfully"));
        } catch (Exception e) {
            log.error("Upload failed", e);
            return error(HttpStatus.BAD_GATEWAY, "Image upload failed, please try again later");
        }
    }

    @PostMapping("/profile-picture")
    public ResponseEntity<Map<String, Object>> uploadProfilePicture(@RequestParam("file") MultipartFile file,
                                                                    Authentication authentication) {
        String problem = validateImage(file);
        if (problem != null) {
            return error(HttpStatus.BAD_REQUEST, problem);
        }
        try {
            User user = currentUser(authentication);
            String url = storage.uploadProfilePicture(user.getId(), file);
            User updated = userService.updateProfilePicture(user.getId(), url);
            return ResponseEntity.ok(Map.of(
                    "url", url,
                    "message", "Profile picture updated successfully",
                    "userId", updated.getId()));
        } catch (Exception e) {
            log.error("Profile picture upload failed", e);
            return error(HttpStatus.BAD_GATEWAY, "Image upload failed, please try again later");
        }
    }

    /** Deletes one of the caller's own uploads, given its URL. */
    @DeleteMapping("/delete")
    public ResponseEntity<Map<String, Object>> deleteFile(@RequestParam(value = "url", required = false) String url,
                                                          @RequestParam(value = "fileName", required = false) String fileName,
                                                          Authentication authentication) {
        String target = url != null ? url : fileName;
        if (target == null || target.isBlank()) {
            return error(HttpStatus.BAD_REQUEST, "Missing url");
        }
        User user = currentUser(authentication);
        if (!storage.isOwnedBy(target, user.getId())) {
            return error(HttpStatus.FORBIDDEN, "You can only delete your own files");
        }
        try {
            storage.deleteByUrl(target);
            return ResponseEntity.ok(Map.of("message", "File deleted successfully"));
        } catch (Exception e) {
            log.error("Delete failed", e);
            return error(HttpStatus.BAD_GATEWAY, "Could not delete the file");
        }
    }

    private User currentUser(Authentication authentication) {
        UserDetails userDetails = (UserDetails) authentication.getPrincipal();
        return userService.getUserByEmail(userDetails.getUsername());
    }

    private static String validateImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return "File is empty";
        }
        String type = file.getContentType();
        if (type == null || !type.startsWith("image/")) {
            return "Only image files are allowed";
        }
        if (file.getSize() > MAX_BYTES) {
            return "File size must be less than 5MB";
        }
        return null;
    }

    private static ResponseEntity<Map<String, Object>> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of("message", message));
    }
}
