package kr.co.ticketon.admin.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import kr.co.ticketon.admin.dto.EventImageResponse;
import kr.co.ticketon.admin.service.EventImageService;
import kr.co.ticketon.global.response.ApiResponse;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/admin/events/image")
@RequiredArgsConstructor
public class EventImageController {

    private final EventImageService eventImageService;

    /**
     * 이벤트 이미지 업로드
     */
    @PostMapping
    public ResponseEntity<ApiResponse<EventImageResponse>> upload(
            @RequestPart("file") MultipartFile file) {

        String imageUrl = eventImageService.upload(file);

        return ResponseEntity.ok(
                ApiResponse.ok(new EventImageResponse(imageUrl))
        );
    }

    /**
     * 이벤트 저장 실패 등으로 사용하지 않게 된 이미지 정리
     */
    @DeleteMapping
    public ResponseEntity<ApiResponse<Void>> deleteUnusedImage(
            @RequestParam String imageUrl) {

        eventImageService.deleteIfUnused(imageUrl);

        return ResponseEntity.ok(ApiResponse.ok());
    }
}