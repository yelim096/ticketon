package kr.co.ticketon.auth.captcha;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import javax.imageio.ImageIO;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.global.util.RandomUtil;

/**
 * 보안문자 발급·검증 (외부 서비스 없이 JDK 만으로 이미지 생성).
 *
 * - 정답은 서버 메모리에 captchaId → 정답 으로 3분간 보관하고, 검증은 한 번만 가능하다 (맞든 틀리든 폐기).
 * - 서버를 여러 대로 늘리면 Redis 등 공용 저장소로 옮겨야 한다. (포트폴리오 단일 서버 기준)
 * - 서버에 폰트가 하나도 없는 최소 리눅스 이미지라면 fontconfig 패키지가 필요하다.
 */
@Service
public class CaptchaService {

    /** 헷갈리는 글자(0/O, 1/I/L) 제외 */
    private static final String ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    private static final int LENGTH = 5;
    private static final Duration TTL = Duration.ofMinutes(3);
    private static final int MAX_ENTRIES = 10_000;

    private static final int WIDTH = 160;
    private static final int HEIGHT = 56;
    private static final int NOISE_LINES = 6;
    private static final int NOISE_DOTS = 120;

    /** captchaId → 정답 */
    private final Map<String, String> answers = new ConcurrentHashMap<>();
    /** captchaId → 만료시각 */
    private final Map<String, Instant> expiries = new ConcurrentHashMap<>();

    /**
     * 새 보안문자 발급.
     *
     * @return { "captchaId": "...", "image": "data:image/png;base64,...", "expiresInSeconds": 180 }
     *         image 는 &lt;img src={image}&gt; 에 그대로 넣을 수 있다.
     */
    public Map<String, Object> issue() {
        if (answers.size() >= MAX_ENTRIES) {
            removeExpired();
			// 만료된 것을 지워도 가득 차 있으면 연타·공격 중 → 더 만들지 않는다 (메모리·CPU 보호)
            if (answers.size() >= MAX_ENTRIES) {
                throw BusinessException.withArgs(ErrorCode.TOO_MANY_REQUESTS, 60);
            }
        }
        String captchaId = UUID.randomUUID().toString();
        String answer = RandomUtil.randomString(ALPHABET, LENGTH);
        expiries.put(captchaId, Instant.now().plus(TTL));
        answers.put(captchaId, answer);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("captchaId", captchaId);
        result.put("image", "data:image/png;base64," + Base64.getEncoder().encodeToString(createPng(answer)));
        result.put("expiresInSeconds", TTL.toSeconds());
        return result;
    }

    /** 대소문자 구분 없이 비교. 한 번 검증하면 폐기 */
    public boolean verify(String captchaId, String answer) {
        if (captchaId == null || answer == null) {
            return false;
        }
        String expected = answers.remove(captchaId);
        Instant expiresAt = expiries.remove(captchaId);
        return expected != null && expiresAt != null
                && Instant.now().isBefore(expiresAt)
                && expected.equals(answer.trim().toUpperCase(Locale.ROOT));
    }

    @Scheduled(fixedDelay = 60_000)
    public void removeExpired() {
        Instant now = Instant.now();
        expiries.entrySet().removeIf(entry -> {
            boolean expired = !now.isBefore(entry.getValue());
            if (expired) {
                answers.remove(entry.getKey());
            }
            return expired;
        });
    }

    /** 글자마다 각도·위치를 흔들고 방해선·점을 그려 자동 인식을 어렵게 한다 */
    private byte[] createPng(String text) {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setColor(new Color(245, 246, 250));
            g.fillRect(0, 0, WIDTH, HEIGHT);

            // 방해선
            g.setStroke(new BasicStroke(1.6f));
            for (int i = 0; i < NOISE_LINES; i++) {
                g.setColor(randomColor(120, 200));
                g.drawLine(RandomUtil.nextInt(WIDTH), RandomUtil.nextInt(HEIGHT),
                        RandomUtil.nextInt(WIDTH), RandomUtil.nextInt(HEIGHT));
            }

            // 글자
            Font font = new Font(Font.SANS_SERIF, Font.BOLD, 32);
            int charWidth = (WIDTH - 20) / text.length();
            for (int i = 0; i < text.length(); i++) {
                AffineTransform original = g.getTransform();
                int x = 12 + i * charWidth + RandomUtil.nextInt(6);
                int y = 38 + RandomUtil.nextInt(9) - 4;
                g.rotate(Math.toRadians(RandomUtil.nextInt(41) - 20), x + charWidth / 2.0, y - 12);
                g.setFont(font);
                g.setColor(randomColor(20, 110));
                g.drawString(String.valueOf(text.charAt(i)), x, y);
                g.setTransform(original);
            }

            // 방해점
            for (int i = 0; i < NOISE_DOTS; i++) {
                g.setColor(randomColor(100, 220));
                g.fillRect(RandomUtil.nextInt(WIDTH), RandomUtil.nextInt(HEIGHT), 2, 2);
            }
        } finally {
            g.dispose();
        }

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Color randomColor(int min, int max) {
        int range = max - min;
        return new Color(min + RandomUtil.nextInt(range), min + RandomUtil.nextInt(range),
                min + RandomUtil.nextInt(range));
    }
}
