package com.web.nrs.service;

import net.coobird.thumbnailator.Thumbnails;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import jakarta.annotation.PostConstruct;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.UUID;

@Service
public class CloudinaryStorageService {

    @Value("${file.upload-dir:/home/ubuntu/nrs-uploads/}")
    private String uploadDir;

    @Value("${server.servlet.context-path:/NRS}")
    private String contextPath;

    @PostConstruct
    public void init() {
        try {
            Path rootPath = Paths.get(uploadDir);
            if (!Files.exists(rootPath)) {
                Files.createDirectories(rootPath);
            }
        } catch (IOException e) {
            System.err.println("Could not initialize upload directory: " + e.getMessage());
        }
    }

    public String compressAndUploadImage(String folderName, MultipartFile file) throws IOException {
        String sanitizedFolder = sanitizeFolderName(folderName);
        Path targetDir = Paths.get(uploadDir, sanitizedFolder);
        if (!Files.exists(targetDir)) {
            Files.createDirectories(targetDir);
        }

        String extension = getFileExtension(file.getOriginalFilename(), ".jpg");
        String uniqueFilename = UUID.randomUUID().toString() + extension;
        Path targetFile = targetDir.resolve(uniqueFilename);

        // Compress and resize image using Thumbnailator
        try (InputStream in = file.getInputStream();
             FileOutputStream out = new FileOutputStream(targetFile.toFile())) {
            Thumbnails.of(in)
                    .size(1080, 1080)
                    .outputQuality(0.75)
                    .toOutputStream(out);
        } catch (Exception ex) {
            // Fallback: direct save if format not supported by image processor
            file.transferTo(targetFile.toFile());
        }

        // Relative path used as objectKey / publicId
        return (sanitizedFolder.isEmpty() ? uniqueFilename : sanitizedFolder + "/" + uniqueFilename).replace("\\", "/");
    }

    public Map<String, String> uploadDocument(String folderName, MultipartFile file) throws IOException {
        String sanitizedFolder = sanitizeFolderName(folderName);
        Path targetDir = Paths.get(uploadDir, sanitizedFolder);
        if (!Files.exists(targetDir)) {
            Files.createDirectories(targetDir);
        }

        String originalName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "document";
        String extension = getFileExtension(originalName, "");
        String uniqueFilename = UUID.randomUUID().toString() + extension;
        Path targetFile = targetDir.resolve(uniqueFilename);

        file.transferTo(targetFile.toFile());

        String relativePath = (sanitizedFolder.isEmpty() ? uniqueFilename : sanitizedFolder + "/" + uniqueFilename).replace("\\", "/");
        String url = generateUrl(relativePath);

        return Map.of(
            "public_id", relativePath,
            "url", url
        );
    }

    public void deleteImage(String publicId) {
        deleteLocalFile(publicId);
    }

    public void deleteDocument(String publicId) {
        deleteLocalFile(publicId);
    }

    private void deleteLocalFile(String publicId) {
        if (publicId == null || publicId.trim().isEmpty()) {
            return;
        }
        try {
            // If full URL was passed in, strip base URL
            String path = publicId.trim();
            if (path.contains("/uploads/")) {
                path = path.substring(path.indexOf("/uploads/") + "/uploads/".length());
            }
            Path targetFile = Paths.get(uploadDir, path);
            Files.deleteIfExists(targetFile);
        } catch (Exception e) {
            System.err.println("Failed to delete local file: " + publicId + " - " + e.getMessage());
        }
    }

    public String generateUrl(String publicId) {
        if (publicId == null || publicId.trim().isEmpty()) {
            return "";
        }
        String cleanId = publicId.trim();
        // If it's already an absolute or HTTP URL, return as-is
        if (cleanId.startsWith("http://") || cleanId.startsWith("https://")) {
            return cleanId;
        }
        if (cleanId.startsWith("/NRS/uploads/") || cleanId.startsWith("/uploads/")) {
            return cleanId;
        }

        String cp = contextPath != null ? contextPath.trim() : "";
        if (cp.endsWith("/")) {
            cp = cp.substring(0, cp.length() - 1);
        }
        if (!cleanId.startsWith("/")) {
            cleanId = "/" + cleanId;
        }
        return cp + "/uploads" + cleanId;
    }

    private String sanitizeFolderName(String folderName) {
        if (folderName == null) return "";
        return java.util.Arrays.stream(folderName.split("[/\\\\]"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(java.util.stream.Collectors.joining("/"));
    }

    private String getFileExtension(String filename, String defaultExt) {
        if (filename == null || !filename.contains(".")) {
            return defaultExt;
        }
        return filename.substring(filename.lastIndexOf("."));
    }
}
