package com.warrantyguard;

import com.warrantyguard.service.InvoiceFieldExtractor;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class InvoiceFieldExtractorTest {
    private final InvoiceFieldExtractor x = new InvoiceFieldExtractor();
    private static final String TEXT = "ACME Stores\nInvoice No: INV-84291\nInvoice Date: 14/05/2024\nSubtotal 1000.00\nGrand Total: Rs. 1,180.50\n";

    @Test void extractsInvoiceNumber() { assertEquals("INV-84291", x.invoiceNumber(TEXT).orElseThrow()); }
    @Test void extractsDayFirstDate() { assertEquals(LocalDate.of(2024, 5, 14), x.invoiceDate(TEXT).orElseThrow()); }
    @Test void extractsGrandTotal() { assertEquals(new BigDecimal("1180.50"), x.totalAmount(TEXT).orElseThrow()); }
    @Test void reportsMissingFields() { assertEquals(3, x.missingFields("nothing useful here").size()); }
}
