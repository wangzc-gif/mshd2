package com.mshd2.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLConnection;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

@Component
public class DemoMediaFactory {
    private final Path mediaDir;

    public DemoMediaFactory(@Value("${app.media-dir}") String mediaDir) {
        System.setProperty("java.awt.headless", "true");
        this.mediaDir = Path.of(mediaDir).toAbsolutePath().normalize();
    }

    public MediaInfo image(String id, String title, String subtitle, int variant) throws IOException {
        Files.createDirectories(mediaDir);
        String filename = id + ".png";
        Path target = mediaDir.resolve(filename);
        BufferedImage image = new BufferedImage(1200, 675, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        Color c1 = switch (variant % 3) {
            case 0 -> new Color(17, 47, 92);
            case 1 -> new Color(92, 32, 30);
            default -> new Color(21, 74, 63);
        };
        Color c2 = switch (variant % 3) {
            case 0 -> new Color(52, 130, 201);
            case 1 -> new Color(196, 86, 48);
            default -> new Color(83, 160, 116);
        };
        g.setPaint(new GradientPaint(0, 0, c1, 1200, 675, c2));
        g.fillRect(0, 0, 1200, 675);
        g.setColor(new Color(255, 255, 255, 32));
        for (int i = 0; i < 8; i++) {
            g.fillRoundRect(80 + i * 135, 80 + (i % 3) * 160, 90, 260, 18, 18);
        }
        g.setColor(Color.WHITE);
        g.setFont(new Font("Microsoft YaHei", Font.BOLD, 54));
        g.drawString(title, 80, 360);
        g.setFont(new Font("Microsoft YaHei", Font.PLAIN, 28));
        g.drawString(subtitle, 82, 425);
        g.setFont(new Font("Microsoft YaHei", Font.PLAIN, 20));
        g.drawString("MSHD 2.0 演示数据 · 现场灾情图片", 82, 585);
        g.dispose();
        ImageIO.write(image, "png", target.toFile());
        return info(target, filename, "image/png");
    }

    public MediaInfo audio(String id) throws IOException {
        Files.createDirectories(mediaDir);
        String filename = id + ".wav";
        Path target = mediaDir.resolve(filename);
        int sampleRate = 22050;
        int seconds = 2;
        int samples = sampleRate * seconds;
        byte[] data = new byte[samples * 2];
        for (int i = 0; i < samples; i++) {
            double t = i / (double) sampleRate;
            short value = (short) (Math.sin(2 * Math.PI * 440 * t) * 0.25 * Short.MAX_VALUE);
            data[i * 2] = (byte) (value & 0xFF);
            data[i * 2 + 1] = (byte) ((value >> 8) & 0xFF);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write("RIFF".getBytes(StandardCharsets.US_ASCII));
        writeIntLE(out, 36 + data.length);
        out.write("WAVE".getBytes(StandardCharsets.US_ASCII));
        out.write("fmt ".getBytes(StandardCharsets.US_ASCII));
        writeIntLE(out, 16);
        writeShortLE(out, 1);
        writeShortLE(out, 1);
        writeIntLE(out, sampleRate);
        writeIntLE(out, sampleRate * 2);
        writeShortLE(out, 2);
        writeShortLE(out, 16);
        out.write("data".getBytes(StandardCharsets.US_ASCII));
        writeIntLE(out, data.length);
        out.write(data);
        Files.write(target, out.toByteArray());
        return info(target, filename, "audio/wav");
    }

    public MediaInfo video(String id) throws IOException {
        Files.createDirectories(mediaDir);
        String filename = id + ".mp4";
        Path target = mediaDir.resolve(filename);
        ClassPathResource resource = new ClassPathResource("demo/demo.mp4");
        if (!resource.exists()) {
            throw new IOException("演示视频资源 demo/demo.mp4 不存在");
        }
        try (InputStream input = resource.getInputStream()) {
            Files.copy(input, target, StandardCopyOption.REPLACE_EXISTING);
        }
        return info(target, filename, "video/mp4");
    }

    public MediaInfo other(String id, String content) throws IOException {
        Files.createDirectories(mediaDir);
        String filename = id + ".txt";
        Path target = mediaDir.resolve(filename);
        Files.writeString(target, content, StandardCharsets.UTF_8);
        return info(target, filename, "text/plain");
    }

    private MediaInfo info(Path path, String filename, String mime) throws IOException {
        return new MediaInfo(path.getFileName().toString(), filename, Files.size(path), mime);
    }

    private void writeIntLE(ByteArrayOutputStream out, int value) throws IOException {
        byte[] bytes = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array();
        out.write(bytes);
    }

    private void writeShortLE(ByteArrayOutputStream out, int value) throws IOException {
        byte[] bytes = ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort((short) value).array();
        out.write(bytes);
    }

    public record MediaInfo(String mediaPath, String mediaName, long size, String mime) {
    }
}
