package com.warrantyguard.service;

import com.warrantyguard.config.AppProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.sourceforge.tess4j.Tesseract;
import org.springframework.stereotype.Service;

import java.awt.image.BufferedImage;
import java.util.Optional;

/**
 * Real OCR through Tesseract (Tess4J). If the native Tesseract library or language data is not installed
 * the call returns empty and the caller records ocrStatus=UNAVAILABLE - results are never faked.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OcrService {
    private final AppProperties props;

    public Optional<String> read(BufferedImage image) {
        if (!props.getOcr().isEnabled()) return Optional.empty();
        try {
            Tesseract t = new Tesseract();
            String path = props.getOcr().getTessdataPath();
            if (path != null && !path.isBlank()) t.setDatapath(path);   // folder containing eng.traineddata
            t.setLanguage(props.getOcr().getLanguage());
            String text = t.doOCR(image);
            return Optional.of(text == null ? "" : text.trim());
        } catch (Throwable e) {   // Throwable on purpose: a missing native library throws UnsatisfiedLinkError, not Exception
            log.warn("OCR unavailable: {}", e.toString());
            return Optional.empty();
        }
    }
}
