package com.warrantyguard;

import com.warrantyguard.service.ImageForensics;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.*;

class ImageForensicsTest {
    private final ImageForensics f = new ImageForensics();

    private BufferedImage gradient(boolean vertical) {
        BufferedImage img = new BufferedImage(90, 80, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        for (int i = 0; i < 90; i++) { g.setColor(new Color(i * 2, i * 2, i * 2)); if (vertical) g.drawLine(i, 0, i, 80); else g.drawLine(0, i % 80, 90, i % 80); }
        g.dispose();
        return img;
    }

    @Test void identicalImagesHaveZeroDistance() { assertEquals(0, f.hamming(f.dHash(gradient(true)), f.dHash(gradient(true)))); }
    @Test void differentImagesAreFarApart() { assertTrue(f.hamming(f.dHash(gradient(true)), f.dHash(gradient(false))) > 5); }
}
