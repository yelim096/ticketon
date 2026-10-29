package kr.co.ticketon.admin.util;

import java.time.LocalDate;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/*
 * CSV 파일 응답 만들기 (예매·매출 다운로드 공용).
 * 파일 이름: 접두어_시작일_종료일.csv (기간이 없으면 접두어_오늘.csv) — 영문이라 브라우저마다 깨지지 않는다
 */
public final class CsvResponse {

    private static final MediaType TEXT_CSV = MediaType.parseMediaType("text/csv; charset=UTF-8");

    private CsvResponse() {
    }

    public static ResponseEntity<byte[]> of(byte[] csv, String prefix, LocalDate from, LocalDate to) {
        String fileName = (from != null || to != null)
                ? prefix + "_" + (from != null ? from : "") + "_" + (to != null ? to : "") + ".csv"
                : prefix + "_" + LocalDate.now() + ".csv";

        return ResponseEntity.ok()
                .contentType(TEXT_CSV)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(fileName).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")   // 개인정보가 든 파일이라 브라우저 캐시에 남기지 않음
                .body(csv);
    }
}