package com.sisge.ms.service;

import static org.junit.jupiter.api.Assertions.*;

import com.sisge.ms.entity.Concurso;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

class ConcursoExcelParserTests {
    private static final String[] HEADERS = {
            "Num", "Cod", "Escalafon", "Cod.1", "Categoria", "Apellido y Nombre", "DNI", "Cuil",
            "Fec de Ingreso", "Fec de Egreso", "Sit de Revista", "Estado", "Especialidad-Agrup.",
            "Inst Legal", "Nro de Inst", "Fec de Inst", "Toma de razon", "Modificado", "Titulo",
            "CUPOF", "Ingreso Adm Pub", "Antig Total a la fecha", "Adic Puesto", "Unnamed: 22"
    };

    private final ConcursoExcelParser parser = new ConcursoExcelParser();

    @Test
    void propagatesReparticionAndNormalizesVacanteName() throws Exception {
        byte[] workbook = workbook(List.of(
                row("R1", "HOSPITAL CENTRAL"),
                rowWith(0, "1", 1, "CARGO A", 2, "ENF", 3, "A1", 4, "ENFERMERO",
                        5, "VACANTE De RAMIREZ ELSA SUSANA", 6, "30111222", 7, "20301112223",
                        8, "15/03/2024", 11, "VACANTE"),
                new String[HEADERS.length],
                row("R5602", "HOSPITAL NORTE"),
                rowWith(0, "2", 1, "CARGO B", 2, "ADM", 3, "B2", 4, "ADMINISTRATIVO",
                        5, "VACANTE De REQUERIMIENTO 2009", 11, "VACANTE"),
                rowWith(0, "3", 1, "CARGO C", 2, "ADM", 3, "B2", 4, "ADMINISTRATIVO",
                        5, "PEREZ JUAN", 11, "TITULAR")
        ));

        ConcursoExcelParser.ParseResult result = parser.parse(new ByteArrayInputStream(workbook));

        assertEquals(3, result.filas().size());
        assertTrue(result.omitidas().isEmpty());

        Concurso first = result.filas().get(0);
        assertEquals("R1", first.getReparticionCodigo());
        assertEquals("HOSPITAL CENTRAL", first.getReparticionNombre());
        assertEquals("RAMIREZ ELSA SUSANA", first.getNombreLimpio());
        assertEquals("VACANTE", first.getEtiquetaVacante());
        assertTrue(first.isEsVacante());
        assertEquals("VACANTE De RAMIREZ ELSA SUSANA", first.getApellidoYNombre());
        assertEquals(LocalDate.of(2024, 3, 15), first.getFecIngreso());

        Concurso second = result.filas().get(1);
        assertEquals("R5602", second.getReparticionCodigo());
        assertEquals("HOSPITAL NORTE", second.getReparticionNombre());
        assertEquals("REQUERIMIENTO 2009", second.getNombreLimpio());

        Concurso third = result.filas().get(2);
        assertEquals("R5602", third.getReparticionCodigo());
        assertEquals("PEREZ JUAN", third.getNombreLimpio());
        assertNull(third.getEtiquetaVacante());
        assertFalse(third.isEsVacante());
    }

    @Test
    void producesStableKeysAcrossReimports() throws Exception {
        byte[] workbook = workbook(List.of(
                row("R1", "HOSPITAL CENTRAL"),
                rowWith(0, "1", 1, "CARGO A", 2, "ENF", 3, "A1", 4, "ENFERMERO", 5, "PEREZ JUAN"),
                rowWith(0, "2", 1, "CARGO B", 2, "ENF", 3, "A1", 4, "ENFERMERO", 5, "GOMEZ ANA")
        ));

        Set<String> first = keys(parser.parse(new ByteArrayInputStream(workbook)));
        Set<String> second = keys(parser.parse(new ByteArrayInputStream(workbook)));

        assertEquals(2, first.size());
        assertEquals(first, second);
    }

    @Test
    void reportsRowsBeforeAnyReparticion() throws Exception {
        byte[] workbook = workbook(List.of(
                rowWith(0, "1", 1, "CARGO A", 2, "ENF", 3, "A1", 4, "ENFERMERO", 5, "PEREZ JUAN"),
                row("R1", "HOSPITAL CENTRAL"),
                rowWith(0, "2", 1, "CARGO B", 2, "ENF", 3, "A1", 4, "ENFERMERO", 5, "GOMEZ ANA")
        ));

        ConcursoExcelParser.ParseResult result = parser.parse(new ByteArrayInputStream(workbook));

        assertEquals(1, result.filas().size());
        assertEquals(1, result.omitidas().size());
        assertEquals(3, result.omitidas().get(0).fila());
        assertEquals("SIN_REPARTICION", result.omitidas().get(0).motivo());
    }

    @Test
    void rejectsWorkbookWithoutHeaderRow() throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            workbook.createSheet("Hoja1").createRow(0).createCell(0).setCellValue("NOMINADO R");
            workbook.write(output);
            assertThrows(com.sisge.ms.exception.ApiException.class,
                    () -> parser.parse(new ByteArrayInputStream(output.toByteArray())));
        }
    }

    @Test
    void acceptsLegacyXlsWorkbook() throws Exception {
        byte[] workbook = xlsWorkbook(List.of(
                row("R1", "HOSPITAL CENTRAL"),
                rowWith(0, "1", 1, "CARGO A", 2, "ENF", 3, "A1", 4, "ENFERMERO", 5, "PEREZ JUAN")
        ));

        ConcursoExcelParser.ParseResult result = parser.parse(new ByteArrayInputStream(workbook));

        assertEquals(1, result.filas().size());
        assertTrue(result.omitidas().isEmpty());
        assertEquals("R1", result.filas().get(0).getReparticionCodigo());
        assertEquals("PEREZ JUAN", result.filas().get(0).getNombreLimpio());
    }

    @Test
    void readsLastUpdateMetadataFromXlsx() throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            workbook.getProperties().getCoreProperties().setLastModifiedByUser("Oficina de Concursos");
            workbook.getProperties().getCoreProperties().setModified(
                    java.util.Optional.of(Date.from(Instant.parse("2026-01-02T03:04:05Z"))));

            ConcursoExcelParser.ParseResult result = parser.parse(new ByteArrayInputStream(write(workbook, List.of(
                    row("R1", "HOSPITAL CENTRAL"),
                    rowWith(0, "1", 1, "CARGO A", 2, "ENF", 3, "A1", 4, "ENFERMERO", 5, "PEREZ JUAN")))));

            assertEquals("Oficina de Concursos", result.metadata().modificadoPor());
            assertEquals(Instant.parse("2026-01-02T03:04:05Z"), result.metadata().modificadoEn());
        }
    }

    @Test
    void readsLastUpdateMetadataFromLegacyXls() throws Exception {
        try (HSSFWorkbook workbook = new HSSFWorkbook()) {
            workbook.createInformationProperties();
            workbook.getSummaryInformation().setLastAuthor("Oficina de Concursos");
            workbook.getSummaryInformation().setLastSaveDateTime(Date.from(Instant.parse("2026-01-02T03:04:05Z")));

            ConcursoExcelParser.ParseResult result = parser.parse(new ByteArrayInputStream(write(workbook, List.of(
                    row("R1", "HOSPITAL CENTRAL"),
                    rowWith(0, "1", 1, "CARGO A", 2, "ENF", 3, "A1", 4, "ENFERMERO", 5, "PEREZ JUAN")))));

            assertEquals("Oficina de Concursos", result.metadata().modificadoPor());
            assertEquals(Instant.parse("2026-01-02T03:04:05Z"), result.metadata().modificadoEn());
        }
    }

    private static Set<String> keys(ConcursoExcelParser.ParseResult result) {
        return result.filas().stream().map(Concurso::getClaveUnica).collect(Collectors.toSet());
    }

    private static String[] row(String num, String cod) {
        String[] values = new String[HEADERS.length];
        values[0] = num;
        values[1] = cod;
        return values;
    }

    private static String[] rowWith(Object... pairs) {
        String[] values = new String[HEADERS.length];
        for (int index = 0; index < pairs.length; index += 2) {
            values[(Integer) pairs[index]] = (String) pairs[index + 1];
        }
        return values;
    }

    private static byte[] workbook(List<String[]> rows) throws IOException {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            return write(workbook, rows);
        }
    }

    private static byte[] xlsWorkbook(List<String[]> rows) throws IOException {
        try (HSSFWorkbook workbook = new HSSFWorkbook()) {
            return write(workbook, rows);
        }
    }

    private static byte[] write(Workbook workbook, List<String[]> rows) throws IOException {
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Hoja1");
            sheet.createRow(0).createCell(0).setCellValue("NOMINADO R");
            Row header = sheet.createRow(1);
            for (int index = 0; index < HEADERS.length; index++) {
                header.createCell(index).setCellValue(HEADERS[index]);
            }
            int rowIndex = 2;
            for (String[] values : rows) {
                Row row = sheet.createRow(rowIndex++);
                for (int index = 0; index < values.length; index++) {
                    if (values[index] != null) {
                        row.createCell(index).setCellValue(values[index]);
                    }
                }
            }
            workbook.write(output);
            return output.toByteArray();
        }
    }
}
