package kr.co.ticketon.seat.captcha;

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

import org.springframework.stereotype.Service;

import kr.co.ticketon.global.util.RandomUtil;

/**
 * 예매 전용 CAPTCHA 발급 및 검증.
 * 로그인용 auth.captcha.CaptchaService와 저장소/정답을 공유하지 않는다.
 */
@Service
public class SeatCaptchaService {

    private static final String ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    private static final int LENGTH = 6;
    private static final Duration TTL = Duration.ofMinutes(3);
    private static final int MAX_ENTRIES = 10_000;
    private static final int WIDTH = 220;
    private static final int HEIGHT = 72;
    private static final int NOISE_LINES = 8;
    private static final int NOISE_DOTS = 180;

    private final Map<String, String> answers = new ConcurrentHashMap<>();
    private final Map<String, Instant> expiries = new ConcurrentHashMap<>();

    public Map<String, Object> issue() {
        cleanupExpired();

        if (answers.size() >= MAX_ENTRIES) {
            throw new IllegalStateException("보안문자 요청이 많습니다. 잠시 후 다시 시도해 주세요.");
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

    /**
     * CAPTCHA는 정답 여부와 관계없이 한 번 제출하면 폐기한다.
     */
    public boolean verify(String captchaId, String answer) {
        if (captchaId == null || answer == null) {
            return false;
        }

        String expected = answers.remove(captchaId);
        Instant expiresAt = expiries.remove(captchaId);

        return expected != null
                && expiresAt != null
                && Instant.now().isBefore(expiresAt)
                && expected.equals(answer.trim().toUpperCase(Locale.ROOT));
    }

    private void cleanupExpired() {
        Instant now = Instant.now();
        expiries.entrySet().removeIf(entry -> {
            boolean expired = !now.isBefore(entry.getValue());
            if (expired) {
                answers.remove(entry.getKey());
            }
            return expired;
        });
    }

    private byte[] createPng(String text) {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();

        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setColor(new Color(246, 246, 248));
            g.fillRect(0, 0, WIDTH, HEIGHT);

            g.setStroke(new BasicStroke(1.5f));
            for (int i = 0; i < NOISE_LINES; i++) {
                g.setColor(randomColor(125, 205));
                g.drawLine(RandomUtil.nextInt(WIDTH), RandomUtil.nextInt(HEIGHT),
                        RandomUtil.nextInt(WIDTH), RandomUtil.nextInt(HEIGHT));
            }

            Font font = new Font(Font.SANS_SERIF, Font.BOLD, 36);
            int charWidth = (WIDTH - 28) / text.length();

            for (int i = 0; i < text.length(); i++) {
                AffineTransform original = g.getTransform();
                int x = 14 + i * charWidth + RandomUtil.nextInt(7);
                int y = 47 + RandomUtil.nextInt(11) - 5;
                g.rotate(Math.toRadians(RandomUtil.nextInt(37) - 18), x + charWidth / 2.0, y - 12);
                g.setFont(font);
                g.setColor(randomColor(20, 105));
                g.drawString(String.valueOf(text.charAt(i)), x, y);
                g.setTransform(original);
            }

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
        return new Color(
                min + RandomUtil.nextInt(range),
                min + RandomUtil.nextInt(range),
                min + RandomUtil.nextInt(range));
    }
}
