package kr.co.ticketon.seat.captcha;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class SeatCaptchaService {

    private static final String ALPHABET =
            "ABCDEFGHJKMNPQRSTUVWXYZ23456789";

    private static final int LENGTH = 5;
    private static final int TTL_SECONDS = 180;
    private static final int MAX_ENTRIES = 10_000;

    private static final int WIDTH = 160;
    private static final int HEIGHT = 56;
    private static final int NOISE_LINES = 6;
    private static final int NOISE_DOTS = 120;

    private static final Color BACKGROUND =
            new Color(245, 246, 250);

    private final Map<String, String> answers =
            new ConcurrentHashMap<>();

    private final Map<String, Instant> expires =
            new ConcurrentHashMap<>();

    /**
     * 예매용 보안문자를 발급한다.
     */
    public Map<String, Object> issue() {
        cleanupExpired();

        if (answers.size() >= MAX_ENTRIES) {
            throw new IllegalStateException(
                    "보안문자 발급 한도를 초과했습니다."
            );
        }

        String captchaId = UUID.randomUUID().toString();
        String answer = generateAnswer();
        Instant expiresAt = Instant.now().plusSeconds(TTL_SECONDS);

        answers.put(captchaId, answer);
        expires.put(captchaId, expiresAt);

        return Map.of(
                "captchaId", captchaId,
                "image", createImageDataUrl(answer),
                "expiresInSeconds", TTL_SECONDS
        );
    }

    /**
     * 보안문자 정답을 검증한다.
     * 한 번 검증을 시도하면 해당 보안문자는 폐기된다.
     */
    public boolean verify(String captchaId, String answer) {
        if (captchaId == null || answer == null) {
            return false;
        }

        String storedAnswer = answers.remove(captchaId);
        Instant expiresAt = expires.remove(captchaId);

        if (storedAnswer == null || expiresAt == null) {
            return false;
        }

        if (!Instant.now().isBefore(expiresAt)) {
            return false;
        }

        return storedAnswer.equals(
                answer.trim().toUpperCase()
        );
    }

    /**
     * 만료된 보안문자를 60초마다 정리한다.
     */
    @Scheduled(fixedDelay = 60_000)
    public void cleanupExpired() {
        Instant now = Instant.now();

        expires.forEach((captchaId, expiresAt) -> {
            if (!now.isBefore(expiresAt)) {
                expires.remove(captchaId, expiresAt);
                answers.remove(captchaId);
            }
        });
    }

    /**
     * 보안문자 정답을 생성한다.
     */
    private String generateAnswer() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        StringBuilder answer = new StringBuilder(LENGTH);

        for (int i = 0; i < LENGTH; i++) {
            int index = random.nextInt(ALPHABET.length());
            answer.append(ALPHABET.charAt(index));
        }

        return answer.toString();
    }

    /**
     * 보안문자 이미지를 Base64 Data URL로 생성한다.
     */
    private String createImageDataUrl(String text) {
        BufferedImage image = new BufferedImage(
                WIDTH,
                HEIGHT,
                BufferedImage.TYPE_INT_RGB
        );

        Graphics2D g = image.createGraphics();

        try {
            g.setRenderingHint(
                    RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON
            );

            g.setRenderingHint(
                    RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON
            );

            g.setColor(BACKGROUND);
            g.fillRect(0, 0, WIDTH, HEIGHT);

            drawNoise(g);
            drawCharacters(g, text);

        } finally {
            g.dispose();
        }

        try (ByteArrayOutputStream output =
                     new ByteArrayOutputStream()) {

            ImageIO.write(image, "png", output);

            String base64 = Base64.getEncoder()
                    .encodeToString(output.toByteArray());

            return "data:image/png;base64," + base64;

        } catch (IOException e) {
            throw new IllegalStateException(
                    "보안문자 이미지 생성에 실패했습니다.",
                    e
            );
        }
    }

    /**
     * 배경 노이즈 선과 점을 그린다.
     */
    private void drawNoise(Graphics2D g) {
        ThreadLocalRandom random = ThreadLocalRandom.current();

        for (int i = 0; i < NOISE_LINES; i++) {
            g.setColor(new Color(
                    random.nextInt(130, 211),
                    random.nextInt(130, 211),
                    random.nextInt(130, 211)
            ));

            g.drawLine(
                    random.nextInt(WIDTH),
                    random.nextInt(HEIGHT),
                    random.nextInt(WIDTH),
                    random.nextInt(HEIGHT)
            );
        }

        for (int i = 0; i < NOISE_DOTS; i++) {
            g.setColor(new Color(
                    random.nextInt(100, 221),
                    random.nextInt(100, 221),
                    random.nextInt(100, 221)
            ));

            int x = random.nextInt(WIDTH);
            int y = random.nextInt(HEIGHT);

            g.fillOval(x, y, 2, 2);
        }
    }

    /**
     * 글자 크기와 배치를 로그인용 CAPTCHA와 통일한다.
     */
    private void drawCharacters(Graphics2D g, String text) {
        ThreadLocalRandom random = ThreadLocalRandom.current();

        g.setFont(new Font(
                Font.SANS_SERIF,
                Font.BOLD,
                32
        ));

        int charWidth = (WIDTH - 20) / text.length();

        for (int i = 0; i < text.length(); i++) {
            char character = text.charAt(i);

            int x = 10 + (i * charWidth)
                    + random.nextInt(6);

            int y = 38 + random.nextInt(-4, 5);

            Graphics2D charGraphics =
                    (Graphics2D) g.create();

            try {
                charGraphics.setRenderingHint(
                        RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON
                );

                charGraphics.setColor(new Color(
                        random.nextInt(20, 81),
                        random.nextInt(20, 81),
                        random.nextInt(20, 81)
                ));

                double angle = Math.toRadians(
                        random.nextInt(-20, 21)
                );

                AffineTransform transform =
                        new AffineTransform();

                transform.rotate(angle, x, y);
                charGraphics.setTransform(transform);

                charGraphics.drawString(
                        String.valueOf(character),
                        x,
                        y
                );

            } finally {
                charGraphics.dispose();
            }
        }
    }
}