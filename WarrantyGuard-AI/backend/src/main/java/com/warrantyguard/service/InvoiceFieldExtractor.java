package com.warrantyguard.service;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pulls invoice number, date and total out of raw OCR/PDF text with regular expressions. Investigators can correct results in the UI. */
@Component
public class InvoiceFieldExtractor {
    private static final Pattern INVOICE_NO = Pattern.compile("(?i)(?:invoice|inv|bill|receipt)\\s*(?:no\\.?|number|num|#)?\\s*[:#\\-]?\\s*([A-Z0-9][A-Z0-9\\-/]{3,30})");
    private static final Pattern TOTAL = Pattern.compile("(?i)(?:grand\\s+total|total\\s+due|total\\s+amount|amount\\s+due|total)\\s*[:\\-]?\\s*(?:rs\\.?|inr|usd|\\$|\u20B9|\u20AC|\u00A3)?\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)");
    private static final Pattern DATE_ISO = Pattern.compile("\\b(\\d{4}-\\d{2}-\\d{2})\\b");
    private static final Pattern DATE_SLASH = Pattern.compile("\\b(\\d{1,2}[/-]\\d{1,2}[/-]\\d{4})\\b");
    private static final Pattern DATE_DMY_TEXT = Pattern.compile("\\b(\\d{1,2}\\s+[A-Za-z]{3,9}\\s+\\d{4})\\b");
    private static final Pattern DATE_MDY_TEXT = Pattern.compile("\\b([A-Za-z]{3,9}\\s+\\d{1,2},\\s*\\d{4})\\b");

    public Optional<String> invoiceNumber(String text) {
        if (text == null) return Optional.empty();
        Matcher m = INVOICE_NO.matcher(text);
        while (m.find()) {
            String v = m.group(1);
            if (v.chars().anyMatch(Character::isDigit)) return Optional.of(v.toUpperCase());   // must contain a digit, filters words like "Invoice Date"
        }
        return Optional.empty();
    }

    public Optional<BigDecimal> totalAmount(String text) {
        if (text == null) return Optional.empty();
        Matcher m = TOTAL.matcher(text);
        BigDecimal last = null;
        while (m.find()) {
            try { last = new BigDecimal(m.group(1).replace(",", "")); } catch (NumberFormatException ignored) { }
        }
        return Optional.ofNullable(last);   // the last "total" on a bill is normally the grand total
    }

    public Optional<LocalDate> invoiceDate(String text) {
        if (text == null) return Optional.empty();
        Matcher m = DATE_ISO.matcher(text);
        if (m.find()) return parse(m.group(1), "yyyy-MM-dd");
        m = DATE_SLASH.matcher(text);
        if (m.find()) {
            String s = m.group(1).replace('-', '/');
            Optional<LocalDate> d = parse(s, "d/M/yyyy");        // day-first is the default assumption
            return d.isPresent() ? d : parse(s, "M/d/yyyy");
        }
        m = DATE_DMY_TEXT.matcher(text);
        if (m.find()) {
            String s = m.group(1).replaceAll("\\s+", " ");   // lambda below needs an effectively-final variable
            return parse(s, "d MMM yyyy").or(() -> parse(s, "d MMMM yyyy"));
        }
        m = DATE_MDY_TEXT.matcher(text);
        if (m.find()) {
            String s = m.group(1).replaceAll("\\s*,\\s*", ", ");
            return parse(s, "MMM d, yyyy").or(() -> parse(s, "MMMM d, yyyy"));
        }
        return Optional.empty();
    }

    private Optional<LocalDate> parse(String s, String pattern) {
        try { return Optional.of(LocalDate.parse(s, DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH))); }
        catch (Exception e) { return Optional.empty(); }
    }

    public List<String> missingFields(String text) {
        List<String> missing = new java.util.ArrayList<>();
        if (invoiceNumber(text).isEmpty()) missing.add("invoice number");
        if (invoiceDate(text).isEmpty()) missing.add("invoice date");
        if (totalAmount(text).isEmpty()) missing.add("total amount");
        return missing;
    }
}
