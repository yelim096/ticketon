package kr.co.ticketon.admin.controller;

import java.util.List;

import jakarta.validation.Valid;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import kr.co.ticketon.admin.dto.AdminPerformanceImageOrderRequest;
import kr.co.ticketon.admin.dto.AdminPerformanceImageResponse;
import kr.co.ticketon.admin.dto.AdminPerformanceImageUrlRequest;
import kr.co.ticketon.admin.service.AdminPerformanceImageService;
import kr.co.ticketon.global.response.ApiResponse;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/admin/performances/{id}/images")
public class AdminPerformanceImageController {

    private final AdminPerformanceImageService imageService;

    // 이미지 목록 조회
    @GetMapping
    public ApiResponse<List<AdminPerformanceImageResponse>> getImages(
            @PathVariable String id,
            @RequestParam String imageType
    ) {
        return ApiResponse.ok(imageService.getImages(id, imageType));
    }

    // 이미지 파일 업로드
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<List<AdminPerformanceImageResponse>> uploadImage(
            @PathVariable String id,
            @RequestParam String imageType,
            @RequestPart("file") MultipartFile file
    ) {
        return ApiResponse.ok(
                imageService.uploadImage(id, imageType, file)
        );
    }

    // 외부 URL 이미지 등록
    @PostMapping("/url")
    public ApiResponse<List<AdminPerformanceImageResponse>> addImageUrl(
            @PathVariable String id,
            @Valid @RequestBody AdminPerformanceImageUrlRequest request
    ) {
        return ApiResponse.ok(
                imageService.addImageUrl(
                        id,
                        request.imageType(),
                        request.imageUrl()
                )
        );
    }

    // 이미지 삭제
    @DeleteMapping("/{imageId}")
    public ApiResponse<Void> deleteImage(
            @PathVariable String id,
            @PathVariable Long imageId
    ) {
        imageService.deleteImage(id, imageId);
        return ApiResponse.ok(null);
    }

    // INTRO 이미지 순서 변경
    @PutMapping("/{imageId}/order")
    public ApiResponse<List<AdminPerformanceImageResponse>> updateImageOrder(
            @PathVariable String id,
            @PathVariable Long imageId,
            @Valid @RequestBody AdminPerformanceImageOrderRequest request
    ) {
        return ApiResponse.ok(
                imageService.updateImageOrder(
                        id,
                        imageId,
                        request.displayOrder()
                )
        );
    }
}