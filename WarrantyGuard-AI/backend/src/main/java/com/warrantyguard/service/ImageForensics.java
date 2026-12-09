package com.warrantyguard.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.springframework.stereotype.Component;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Lightweight, dependency-free forensic signals. IMPORTANT: every result is a SIGNAL that needs human review,
 * never proof of tampering (a screenshot, re-save or heavy compression can trigger the same signals).
 */
@Component
public class ImageForensics {
    private static final Pattern EDITORS = Pattern.compile("(?i)photoshop|gimp|canva|illustrator|paint|smallpdf|ilovepdf|sejda|foxit phantom|pdf editor|pdfescape");

    /** 64-bit difference hash: visually similar images produce hashes that differ in only a few bits. */
    public String dHash(BufferedImage src) {
        BufferedImage g = new BufferedImage(9, 8, BufferedImage.TYPE_BYTE_GRAY);   // shrink to 9x8 greyscale
        Graphics2D gr = g.createGraphics();
        gr.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        gr.drawImage(src, 0, 0, 9, 8, null);
        gr.dispose();
        long hash = 0;
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                int left = g.getRaster().getSample(x, y, 0);
                int right = g.getRaster().getSample(x + 1, y, 0);
                hash = (hash << 1) | (left > right ? 1 : 0);   // 1 bit per neighbouring pixel pair
            }
        }
        return String.format("%016x", hash);
    }

    /** Number of differing bits between two hashes (0 = identical look). */
    public int hamming(String a, String b) {
        return Long.bitCount(Long.parseUnsignedLong(a, 16) ^ Long.parseUnsignedLong(b, 16));
    }

    /** Error-level-analysis style check: re-compress as JPEG and look for blocks whose error differs strongly from the rest. */
    public Optional<String> elaSignal(BufferedImage src) {
        try {
            int w = src.getWidth(), h = src.getHeight();
            if (w < 64 || h < 64) return Optional.empty();
            BufferedImage rgb = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = rgb.createGraphics();
            g.drawImage(src, 0, 0, null);
            g.dispose();

            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            ImageWriter writer = ImageIO.getImageWritersByFormatName("jpg").next();
            ImageWriteParam p = writer.getDefaultWriteParam();
            p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            p.setCompressionQuality(0.75f);
            try (ImageOutputStream ios = ImageIO.createImageOutputStream(bos)) {
                writer.setOutput(ios);
                writer.write(null, new IIOImage(rgb, null, null), p);
            }
            writer.dispose();
            BufferedImage re = ImageIO.read(new ByteArrayInputStream(bos.toByteArray()));

            int B = 16;
            List<Double> blocks = new ArrayList<>();
            for (int by = 0; by + B <= h; by += B) {
                for (int bx = 0; bx + B <= w; bx += B) {
                    double sum = 0;
                    for (int y = by; y < by + B; y++) for (int x = bx; x < bx + B; x++) {
                        int a = rgb.getRGB(x, y), c = re.getRGB(x, y);
                        sum += Math.abs(((a >> 16) & 255) - ((c >> 16) & 255)) + Math.abs(((a >> 8) & 255) - ((c >> 8) & 255)) + Math.abs((a & 255) - (c & 255));
                    }
                    blocks.add(sum / (B * B * 3.0));
                }
            }
            if (blocks.size() < 20) return Optional.empty();
            double mean = blocks.stream().mapToDouble(d -> d).average().orElse(0);
            double sd = Math.sqrt(blocks.stream().mapToDouble(d -> (d - mean) * (d - mean)).average().orElse(0));
            double max = blocks.stream().mapToDouble(d -> d).max().orElse(0);
            if (mean > 1.0 && sd / mean > 1.2 && max > 4 * mean)
                return Optional.of("Uneven JPEG re-compression error levels (possible local editing, or just a screenshot/heavy compression)");
            return Optional.empty();
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    /** PDF metadata signals: edited with an image/PDF editor, or modified long after creation. */
    public List<String> pdfMetadataSignals(PDDocument pdf) {
        List<String> notes = new ArrayList<>();
        PDDocumentInformation info = pdf.getDocumentInformation();
        if (info == null) return notes;
        String tool = (info.getProducer() == null ? "" : info.getProducer()) + " " + (info.getCreator() == null ? "" : info.getCreator());
        if (EDITORS.matcher(tool).find()) notes.add("PDF produced/edited with software commonly used for editing: " + tool.trim());
        Calendar created = info.getCreationDate(), modified = info.getModificationDate();
        if (created != null && modified != null) {
            long days = (modified.getTimeInMillis() - created.getTimeInMillis()) / 86_400_000L;
            if (days >= 1) notes.add("PDF modification date is " + days + " day(s) after its creation date");
        }
        return notes;
    }
}
