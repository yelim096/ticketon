package kr.co.ticketon.admin.service;

import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import kr.co.ticketon.admin.dto.AdminPerformanceImageResponse;
import kr.co.ticketon.admin.repository.AdminPerformanceRepository;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.performance.entity.PerformanceImage;
import kr.co.ticketon.performance.repository.PerformanceImageRepository;
import kr.co.ticketon.performance.service.PerformanceImageStorageService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AdminPerformanceImageService {

    private static final String ADMIN_ID_PREFIX = "TO";

    private final AdminPerformanceRepository performanceRepository;
    private final PerformanceImageRepository imageRepository;
    private final PerformanceImageStorageService storageService;

    // 이미지 목록 조회
    @Transactional(readOnly = true)
    public List<AdminPerformanceImageResponse> getImages(
            String performanceId,
            String imageType
    ) {
        validateAdminPerformance(performanceId);

        String type = normalizeImageType(imageType);

        return imageRepository
                .findByPerformanceIdAndImageTypeIgnoreCaseOrderByDisplayOrderAscImageIdAsc(
                        performanceId,
                        type
                )
                .stream()
                .map(AdminPerformanceImageResponse::from)
                .toList();
    }

    // 이미지 파일 업로드
    @Transactional
    public List<AdminPerformanceImageResponse> uploadImage(
            String performanceId,
            String imageType,
            MultipartFile file
    ) {
        validateAdminPerformance(performanceId);

        String type = normalizeImageType(imageType);

        // 파일을 먼저 서버에 저장
        String newImageUrl = storageService.store(file, type);

        try {
            saveImage(performanceId, type, newImageUrl);

            return getImages(performanceId, type);

        } catch (RuntimeException e) {
            // DB 저장 실패 시 방금 업로드한 파일 제거
            storageService.delete(newImageUrl);
            throw e;
        }
    }

    // 외부 URL 이미지 등록
    @Transactional
    public List<AdminPerformanceImageResponse> addImageUrl(
            String performanceId,
            String imageType,
            String imageUrl
    ) {
        validateAdminPerformance(performanceId);

        String type = normalizeImageType(imageType);

        if (imageUrl == null || imageUrl.isBlank()) {
            throw new IllegalArgumentException("이미지 URL이 필요합니다.");
        }

        String url = imageUrl.trim();

        if (url.length() > 1000) {
            throw new IllegalArgumentException("이미지 URL은 1000자 이하여야 합니다.");
        }

        if (!url.startsWith("https://") && !url.startsWith("http://")) {
            throw new IllegalArgumentException("HTTP 또는 HTTPS 이미지 URL만 등록할 수 있습니다.");
        }

        saveImage(performanceId, type, url);

        return getImages(performanceId, type);
    }

    // POSTER 또는 INTRO 이미지 저장
    private void saveImage(
            String performanceId,
            String imageType,
            String imageUrl
    ) {
        if ("POSTER".equals(imageType)) {

            List<PerformanceImage> posters =
                    imageRepository
                            .findByPerformanceIdAndImageTypeIgnoreCaseOrderByDisplayOrderAscImageIdAsc(
                                    performanceId,
                                    "POSTER"
                            );

            String oldImageUrl = posters.isEmpty()
                    ? null
                    : posters.get(0).getImageUrl();

            if (!posters.isEmpty()) {
                PerformanceImage poster = posters.get(0);
                poster.updateImageUrl(imageUrl);
                poster.updateDisplayOrder(1);

                // 혹시 기존 데이터에 포스터가 여러 개라면 나머지는 제거
                for (int i = 1; i < posters.size(); i++) {
                    imageRepository.delete(posters.get(i));
                }
            } else {
                imageRepository.save(PerformanceImage.builder()
                        .performanceId(performanceId)
                        .imageType("POSTER")
                        .imageUrl(imageUrl)
                        .displayOrder(1)
                        .build());
            }

            // 기존 내부 파일은 DB 변경 커밋 후 참조 여부를 확인하고 삭제
            deleteInternalFileAfterCommit(oldImageUrl);

        } else {

            int nextOrder = imageRepository.findMaxDisplayOrder(
                    performanceId,
                    "INTRO"
            ) + 1;

            imageRepository.save(PerformanceImage.builder()
                    .performanceId(performanceId)
                    .imageType("INTRO")
                    .imageUrl(imageUrl)
                    .displayOrder(nextOrder)
                    .build());
        }
    }

    // 이미지 개별 삭제
    @Transactional
    public void deleteImage(
            String performanceId,
            Long imageId
    ) {
        validateAdminPerformance(performanceId);

        PerformanceImage image = imageRepository
                .findByImageIdAndPerformanceId(imageId, performanceId)
                .orElseThrow(() -> new IllegalArgumentException("이미지를 찾을 수 없습니다."));

        String oldImageUrl = image.getImageUrl();
        String imageType = image.getImageType();

        imageRepository.delete(image);

        // INTRO 삭제 후 순서 재정렬
        if ("INTRO".equalsIgnoreCase(imageType)) {
            reorderIntroImages(performanceId);
        }

        deleteInternalFileAfterCommit(oldImageUrl);
    }

    // INTRO 표시 순서 변경
    @Transactional
    public List<AdminPerformanceImageResponse> updateImageOrder(
            String performanceId,
            Long imageId,
            Integer displayOrder
    ) {
        validateAdminPerformance(performanceId);

        if (displayOrder == null || displayOrder < 1) {
            throw new IllegalArgumentException("표시 순서는 1 이상이어야 합니다.");
        }

        PerformanceImage image = imageRepository
                .findByImageIdAndPerformanceId(imageId, performanceId)
                .orElseThrow(() -> new IllegalArgumentException("이미지를 찾을 수 없습니다."));

        if (!"INTRO".equalsIgnoreCase(image.getImageType())) {
            throw new IllegalArgumentException("INTRO 이미지의 순서만 변경할 수 있습니다.");
        }

        List<PerformanceImage> images =
                imageRepository
                        .findByPerformanceIdAndImageTypeIgnoreCaseOrderByDisplayOrderAscImageIdAsc(
                                performanceId,
                                "INTRO"
                        );

        int targetIndex = Math.min(displayOrder - 1, images.size() - 1);

        images.remove(image);
        images.add(targetIndex, image);

        for (int i = 0; i < images.size(); i++) {
            images.get(i).updateDisplayOrder(i + 1);
        }

        return images.stream()
                .map(AdminPerformanceImageResponse::from)
                .toList();
    }

    // INTRO 이미지 순서 재정렬
    private void reorderIntroImages(String performanceId) {

        List<PerformanceImage> images =
                imageRepository
                        .findByPerformanceIdAndImageTypeIgnoreCaseOrderByDisplayOrderAscImageIdAsc(
                                performanceId,
                                "INTRO"
                        );

        for (int i = 0; i < images.size(); i++) {
            images.get(i).updateDisplayOrder(i + 1);
        }
    }

    // TO 공연만 이미지 관리 가능
    private void validateAdminPerformance(String performanceId) {

        if (performanceId == null
                || !performanceId.startsWith(ADMIN_ID_PREFIX)) {
            throw new BusinessException(ErrorCode.PERFORMANCE_NOT_EDITABLE);
        }

        if (!performanceRepository.existsById(performanceId)) {
            throw new BusinessException(ErrorCode.PERFORMANCE_NOT_FOUND);
        }
    }

    // 이미지 유형 검증
    private String normalizeImageType(String imageType) {

        if (imageType == null || imageType.isBlank()) {
            throw new IllegalArgumentException("이미지 유형이 필요합니다.");
        }

        String type = imageType.trim().toUpperCase(Locale.ROOT);

        if (!type.equals("POSTER") && !type.equals("INTRO")) {
            throw new IllegalArgumentException("이미지 유형은 POSTER 또는 INTRO만 가능합니다.");
        }

        return type;
    }

    // DB 커밋 이후 내부 파일 삭제
    private void deleteInternalFileAfterCommit(String imageUrl) {

        if (!storageService.isInternalImage(imageUrl)) {
            return;
        }

        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {

                    @Override
                    public void afterCommit() {

                        // 다른 이미지 레코드가 같은 파일을 사용하면 삭제하지 않음
                        if (!imageRepository.existsByImageUrl(imageUrl)) {
                            storageService.delete(imageUrl);
                        }
                    }
                }
        );
    }
}