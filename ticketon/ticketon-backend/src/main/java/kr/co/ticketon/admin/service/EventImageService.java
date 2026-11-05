package kr.co.ticketon.admin.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import kr.co.ticketon.event.repository.EventRepository;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class EventImageService {

    private static final long MAX_FILE_SIZE = 10 * 1024 * 1024;

    private static final String IMAGE_URL_PREFIX = "/uploads/events/";

    @Value("${custom.upload-path}")
    private String uploadPath;

    private final EventRepository eventRepository;

    /**
     * 이벤트 이미지 업로드
     */
    public String upload(MultipartFile file) {

        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        if (file.getSize() > MAX_FILE_SIZE) {
            throw new BusinessException(ErrorCode.FILE_TOO_LARGE);
        }

        try {
            byte[] bytes = file.getBytes();

            String extension = detectImageExtension(bytes);

            if (extension == null) {
                throw new BusinessException(ErrorCode.UNSUPPORTED_MEDIA_TYPE);
            }

            String fileName = UUID.randomUUID() + "." + extension;

            Path directory = Paths.get(uploadPath, "events")
                    .toAbsolutePath()
                    .normalize();

            Files.createDirectories(directory);

            Path target = directory.resolve(fileName).normalize();

            if (!target.startsWith(directory)) {
                throw new BusinessException(ErrorCode.INVALID_INPUT);
            }

            Files.copy(
                    new java.io.ByteArrayInputStream(bytes),
                    target,
                    StandardCopyOption.REPLACE_EXISTING
            );

            return IMAGE_URL_PREFIX + fileName;

        } catch (BusinessException e) {
            throw e;
        } catch (IOException e) {
            log.error("이벤트 이미지 저장 실패", e);
            throw new BusinessException(ErrorCode.INTERNAL_ERROR);
        }
    }

    /**
     * 이미지 실제 파일 형식 확인
     */
    private String detectImageExtension(byte[] bytes) {

        if (bytes == null || bytes.length < 12) {
            return null;
        }

        // JPEG
        if ((bytes[0] & 0xFF) == 0xFF
                && (bytes[1] & 0xFF) == 0xD8
                && (bytes[2] & 0xFF) == 0xFF) {
            return "jpg";
        }

        // PNG
        if ((bytes[0] & 0xFF) == 0x89
                && bytes[1] == 0x50
                && bytes[2] == 0x4E
                && bytes[3] == 0x47
                && bytes[4] == 0x0D
                && bytes[5] == 0x0A
                && bytes[6] == 0x1A
                && bytes[7] == 0x0A) {
            return "png";
        }

        // GIF
        if (bytes[0] == 'G'
                && bytes[1] == 'I'
                && bytes[2] == 'F'
                && bytes[3] == '8'
                && (bytes[4] == '7' || bytes[4] == '9')
                && bytes[5] == 'a') {
            return "gif";
        }

        // WEBP
        if (bytes[0] == 'R'
                && bytes[1] == 'I'
                && bytes[2] == 'F'
                && bytes[3] == 'F'
                && bytes[8] == 'W'
                && bytes[9] == 'E'
                && bytes[10] == 'B'
                && bytes[11] == 'P') {
            return "webp";
        }

        return null;
    }

    /**
     * 이벤트에서 사용하지 않는 내부 이미지 파일 삭제
     */
    public void deleteIfUnused(String imageUrl) {

        if (!isInternalEventImage(imageUrl)) {
            return;
        }

        // 다른 이벤트가 사용 중이면 삭제하지 않음
        if (eventRepository.existsByImageUrl(imageUrl)) {
            return;
        }

        try {
            String fileName = imageUrl.substring(IMAGE_URL_PREFIX.length());

            Path directory = Paths.get(uploadPath, "events")
                    .toAbsolutePath()
                    .normalize();

            Path target = directory.resolve(fileName).normalize();

            if (!target.startsWith(directory)) {
                log.warn("잘못된 이벤트 이미지 삭제 경로: {}", imageUrl);
                return;
            }

            Files.deleteIfExists(target);

        } catch (IOException e) {
            log.error("이벤트 이미지 삭제 실패: {}", imageUrl, e);
        }
    }

    /**
     * TicketON 이벤트 업로드 이미지 경로인지 확인
     */
    public boolean isInternalEventImage(String imageUrl) {

        if (imageUrl == null || !imageUrl.startsWith(IMAGE_URL_PREFIX)) {
            return false;
        }

        String fileName = imageUrl.substring(IMAGE_URL_PREFIX.length());

        return fileName.matches(
                "^[0-9a-fA-F-]{36}\\.(jpg|png|gif|webp)$"
        );
    }
}