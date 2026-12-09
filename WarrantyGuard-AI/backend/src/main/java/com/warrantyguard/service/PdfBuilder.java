package com.warrantyguard.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

/** Minimal text-flow PDF writer: word-wrap, automatic page breaks, headings. Uses built-in fonts (no font files needed). */
public class PdfBuilder implements AutoCloseable {
    private static final float MARGIN = 50, LEADING = 14;
    private final PDDocument doc = new PDDocument();
    private final PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private final PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
    private final float width = PDRectangle.A4.getWidth() - 2 * MARGIN;
    private PDPageContentStream cs;
    private float y;

    public PdfBuilder() throws IOException { newPage(); }

    private void newPage() throws IOException {
        if (cs != null) cs.close();
        PDPage page = new PDPage(PDRectangle.A4);
        doc.addPage(page);
        cs = new PDPageContentStream(doc, page);
        y = PDRectangle.A4.getHeight() - MARGIN;
    }

    /** Standard-14 fonts only support WinAnsi: replace anything else so PDFBox does not throw. */
    private String clean(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        for (char ch : s.toCharArray()) sb.append(ch >= 32 && ch <= 255 && !(ch >= 127 && ch <= 159) ? ch : ' ');
        return sb.toString();
    }

    public void title(String t) throws IOException { line(t, bold, 18); y -= 6; }
    public void heading(String t) throws IOException { y -= 8; line(t, bold, 12); }
    public void text(String t) throws IOException { for (String p : clean(t).split("\n")) wrap(p, regular, 10); }
    public void bullet(String t) throws IOException { wrap("- " + clean(t), regular, 10); }

    private void line(String t, PDType1Font f, int size) throws IOException { wrap(clean(t), f, size); }

    private void wrap(String text, PDType1Font f, int size) throws IOException {
        StringBuilder cur = new StringBuilder();
        for (String word : text.split(" ")) {
            String test = cur.length() == 0 ? word : cur + " " + word;
            if (f.getStringWidth(test) / 1000 * size > width && cur.length() > 0) { write(cur.toString(), f, size); cur = new StringBuilder(word); }
            else cur = new StringBuilder(test);
        }
        write(cur.toString(), f, size);
    }

    private void write(String s, PDType1Font f, int size) throws IOException {
        if (y < MARGIN + LEADING) newPage();
        cs.beginText();
        cs.setFont(f, size);
        cs.newLineAtOffset(MARGIN, y);
        cs.showText(s);
        cs.endText();
        y -= Math.max(LEADING, size + 3);
    }

    public byte[] toBytes() throws IOException {
        cs.close();
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        doc.save(bos);
        return bos.toByteArray();
    }

    @Override public void close() throws IOException { doc.close(); }
}
