package com.backend.service;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ReportCsvSafetyTest {
    @Test void quotesDelimitersNewlinesAndFormulaPrefixesCannotBecomeSpreadsheetExpressions() {
        assertEquals("\"Нэр, \"\"тайлбар\"\"\"", ReportExportService.cell("Нэр, \"тайлбар\""));
        assertEquals("\"\"", ReportExportService.cell(null));
        for (String input : new String[]{"=SUM(1,2)", "+1", "-1", "@command", "  =SUM(1,2)", "\uFEFF=SUM(1,2)", "\ttext", "\rtext", "\ntext"}) {
            assertTrue(ReportExportService.cell(input).startsWith("\"'"), input);
        }
        assertEquals("\"Энгийн утга\"", ReportExportService.cell("Энгийн утга"));
    }
}
