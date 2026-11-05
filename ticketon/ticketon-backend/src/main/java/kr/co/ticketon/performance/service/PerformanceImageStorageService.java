package kr.co.ticketon.performance.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class PerformanceImageStorageService {

    private static final long MAX_FILE_SIZE = 10 * 1024 * 1024;

    private static final Set<String> ALLOWED_EXTENSIONS =
            Set.of("jpg", "jpeg", "png", "gif", "webp");

    private static final Set<String> ALLOWED_CONTENT_TYPES =
            Set.of(
                    "image/jpeg",
                    "image/png",
                    "image/gif",
                    "image/webp"
            );

    private final Path uploadRoot;

    public PerformanceImageStorageService(
            @Value("${custom.upload-path}") String uploadPath
    ) {
        this.uploadRoot = Path.of(uploadPath)
                .toAbsolutePath()
                .normalize();
    }

    /**
     * 공연 이미지 파일 저장
     *
     * POSTER -> performances/poster
     * INTRO  -> performances/intro
     */
    public String store(MultipartFile file, String imageType) {

        validateFile(file);

        String type = normalizeImageType(imageType);

        String extension = getExtension(file.getOriginalFilename());

        String directoryName = type.toLowerCase(Locale.ROOT);

        Path targetDirectory = uploadRoot
                .resolve("performances")
                .resolve(directoryName)
                .normalize();

        try {
            Files.createDirectories(targetDirectory);

            String filename = UUID.randomUUID() + "." + extension;

            Path targetPath = targetDirectory
                    .resolve(filename)
                    .normalize();

            if (!targetPath.startsWith(targetDirectory)) {
                throw new IllegalArgumentException(
                        "올바르지 않은 파일 경로입니다."
                );
            }

            try (var inputStream = file.getInputStream()) {
                Files.copy(inputStream, targetPath);
            }

            return "/uploads/performances/"
                    + directoryName
                    + "/"
                    + filename;

        } catch (IOException e) {
            throw new IllegalStateException(
                    "공연 이미지 파일 저장에 실패했습니다.",
                    e
            );
        }
    }

    /**
     * TicketON 서버 내부 공연 이미지인지 확인
     */
    public boolean isInternalImage(String imageUrl) {

        return imageUrl != null
                && imageUrl.startsWith("/uploads/performances/");
    }

    /**
     * 서버 내부 이미지 파일 삭제
     *
     * 외부 URL은 삭제하지 않는다.
     */
    public void delete(String imageUrl) {

        if (!isInternalImage(imageUrl)) {
            return;
        }

        String relativePath = imageUrl.substring(
                "/uploads/performances/".length()
        );

        Path performanceRoot = uploadRoot
                .resolve("performances")
                .normalize();

        Path targetPath = performanceRoot
                .resolve(relativePath)
                .normalize();

        if (!targetPath.startsWith(performanceRoot)) {
            throw new IllegalArgumentException(
                    "올바르지 않은 이미지 경로입니다."
            );
        }

        try {
            Files.deleteIfExists(targetPath);
        } catch (IOException e) {
            throw new IllegalStateException(
                    "공연 이미지 파일 삭제에 실패했습니다.",
                    e
            );
        }
    }

    private void validateFile(MultipartFile file) {

        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException(
                    "업로드할 이미지 파일이 없습니다."
            );
        }

        if (file.getSize() > MAX_FILE_SIZE) {
            throw new IllegalArgumentException(
                    "이미지는 10MB 이하만 업로드할 수 있습니다."
            );
        }

        String extension = getExtension(file.getOriginalFilename());

        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new IllegalArgumentException(
                    "지원하지 않는 이미지 확장자입니다."
            );
        }

        String contentType = file.getContentType();

        if (contentType == null
                || !ALLOWED_CONTENT_TYPES.contains(
                contentType.toLowerCase(Locale.ROOT)
        )) {
            throw new IllegalArgumentException(
                    "지원하지 않는 이미지 형식입니다."
            );
        }
    }

    private String normalizeImageType(String imageType) {

        if (imageType == null || imageType.isBlank()) {
            throw new IllegalArgumentException(
                    "이미지 유형이 필요합니다."
            );
        }

        String type = imageType.trim().toUpperCase(Locale.ROOT);

        if (!type.equals("POSTER") && !type.equals("INTRO")) {
            throw new IllegalArgumentException(
                    "이미지 유형은 POSTER 또는 INTRO만 가능합니다."
            );
        }

        return type;
    }

    private String getExtension(String filename) {

        if (filename == null || filename.isBlank()) {
            throw new IllegalArgumentException(
                    "파일명이 올바르지 않습니다."
            );
        }

        int dotIndex = filename.lastIndexOf('.');

        if (dotIndex < 0 || dotIndex == filename.length() - 1) {
            throw new IllegalArgumentException(
                    "이미지 확장자가 없습니다."
            );
        }

        return filename.substring(dotIndex + 1)
                .toLowerCase(Locale.ROOT);
    }
}