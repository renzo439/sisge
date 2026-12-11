package com.sisge.ms.service;

import com.sisge.ms.entity.Concurso;
import com.sisge.ms.exception.ApiException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.Normalizer;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.apache.poi.hpsf.SummaryInformation;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ooxml.POIXMLProperties;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

/**
 * Lector de {@code Nominado_R.xlsx} / {@code Nominado_R.xls}.
 *
 * <p>El primer renglón contiene un título y el segundo los encabezados reales. Las filas donde
 * {@code Escalafon} está vacío y {@code Num} tiene valor son cabeceras de repartición: definen el
 * código/nombre que se propaga a las vacantes siguientes hasta una fila vacía o una nueva
 * repartición. Las filas sin datos de cargo se descartan.</p>
 */
@Component
public class ConcursoExcelParser {
    private static final String SHEET_NAME = "Hoja1";
    private static final int HEADER_SCAN_LIMIT = 10;
    private static final DataFormatter FORMATTER = new DataFormatter(Locale.forLanguageTag("es-AR"));

    /** Encabezados normalizados (sin tildes, minúsculas y sin signos) a nombre de campo. */
    private static final Map<String, String> HEADER_ALIASES = headerAliases();

    private static final List<String> REQUIRED_HEADERS = List.of("num", "cod", "escalafon", "nombreCompleto");

    private static final List<DateTimeFormatter> DATE_FORMATS = List.of(
            DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("d/M/uuuu"),
            DateTimeFormatter.ofPattern("d/M/uu"),
            DateTimeFormatter.ofPattern("dd/MM/uuuu"),
            DateTimeFormatter.ofPattern("d-M-uuuu"),
            DateTimeFormatter.ofPattern("d-M-uu"),
            DateTimeFormatter.ofPattern("yyyy/MM/dd"),
            DateTimeFormatter.ofPattern("yyyy-M-d"));

    public record FilaOmitida(int fila, String motivo) {
    }

    /** Metadatos que el propio archivo Excel guarda sobre su última actualización. */
    public record ArchivoMetadata(String modificadoPor, Instant modificadoEn) {
        public static final ArchivoMetadata VACIO = new ArchivoMetadata(null, null);
    }

    public record ParseResult(List<Concurso> filas, List<FilaOmitida> omitidas, ArchivoMetadata metadata) {
        public ParseResult(List<Concurso> filas, List<FilaOmitida> omitidas) {
            this(filas, omitidas, ArchivoMetadata.VACIO);
        }
    }

    public ParseResult parse(InputStream input) {
        try (Workbook workbook = WorkbookFactory.create(input)) {
            Sheet sheet = workbook.getSheet(SHEET_NAME);
            if (sheet == null && workbook.getNumberOfSheets() > 0) {
                sheet = workbook.getSheetAt(0);
            }
            if (sheet == null || sheet.getPhysicalNumberOfRows() == 0) {
                throw ApiException.bad("The workbook is empty");
            }
            return read(sheet, metadata(workbook));
        } catch (ApiException exception) {
            throw exception;
        } catch (Exception exception) {
            throw ApiException.bad("Unreadable Excel workbook");
        }
    }

    private static ArchivoMetadata metadata(Workbook workbook) {
        if (workbook instanceof XSSFWorkbook xssf) {
            POIXMLProperties.CoreProperties core = xssf.getProperties().getCoreProperties();
            return new ArchivoMetadata(textOrNull(core.getLastModifiedByUser()), instant(core.getModified()));
        }
        if (workbook instanceof HSSFWorkbook hssf) {
            SummaryInformation summary = hssf.getSummaryInformation();
            return summary == null
                    ? ArchivoMetadata.VACIO
                    : new ArchivoMetadata(textOrNull(summary.getLastAuthor()), instant(summary.getLastSaveDateTime()));
        }
        return ArchivoMetadata.VACIO;
    }

    private static String textOrNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static Instant instant(Date value) {
        return value == null ? null : value.toInstant();
    }

    private ParseResult read(Sheet sheet, ArchivoMetadata metadata) {
        int headerIndex = detectHeaderRow(sheet);
        Map<String, Integer> columns = mapHeader(sheet.getRow(headerIndex));
        validateHeaders(columns);

        List<Concurso> filas = new ArrayList<>();
        List<FilaOmitida> omitidas = new ArrayList<>();
        Map<String, Integer> occurrences = new HashMap<>();

        String reparticionCodigo = null;
        String reparticionNombre = null;

        for (int index = headerIndex + 1; index <= sheet.getLastRowNum(); index++) {
            Row row = sheet.getRow(index);
            if (row == null || blank(row)) {
                continue;
            }
            int sourceRow = index + 1;
            String num = text(row, columns, "num");
            String cod = text(row, columns, "cod");
            String escalafon = text(row, columns, "escalafon");

            // Cabecera de repartición: Escalafon vacío y Num con valor.
            if (isBlank(escalafon) && !isBlank(num)) {
                reparticionCodigo = num;
                reparticionNombre = cod;
                continue;
            }

            if (!hasCargoData(row, columns)) {
                continue;
            }
            if (isBlank(reparticionCodigo)) {
                omitidas.add(new FilaOmitida(sourceRow, "SIN_REPARTICION"));
                continue;
            }

            Concurso concurso = build(row, columns, sourceRow);
            concurso.setReparticionCodigo(reparticionCodigo);
            concurso.setReparticionNombre(reparticionNombre);
            concurso.setClaveUnica(claveUnica(concurso, occurrences));
            filas.add(concurso);
        }

        if (filas.isEmpty()) {
            throw ApiException.bad("The workbook has no data rows");
        }
        return new ParseResult(filas, omitidas, metadata);
    }

    private Concurso build(Row row, Map<String, Integer> columns, int sourceRow) {
        Concurso concurso = new Concurso();
        concurso.setFilaOrigen(sourceRow);
        concurso.setNum(text(row, columns, "num"));
        concurso.setCod(text(row, columns, "cod"));
        concurso.setEscalafon(text(row, columns, "escalafon"));
        concurso.setCodCategoria(text(row, columns, "codCategoria"));
        concurso.setCategoria(text(row, columns, "categoria"));

        String nombreOriginal = text(row, columns, "nombreCompleto");
        Nombre nombre = normalizarNombre(nombreOriginal);
        concurso.setApellidoYNombre(nombreOriginal);
        concurso.setNombreLimpio(nombre.limpio());
        concurso.setEsVacante(nombre.esVacante());
        concurso.setEtiquetaVacante(nombre.etiqueta());

        concurso.setDni(text(row, columns, "dni"));
        concurso.setCuil(text(row, columns, "cuil"));
        concurso.setFecIngreso(date(row, columns, "fecIngreso"));
        concurso.setFecEgreso(date(row, columns, "fecEgreso"));
        concurso.setSitRevista(text(row, columns, "sitRevista"));
        concurso.setEstado(text(row, columns, "estado"));
        concurso.setEspecialidadAgrupamiento(text(row, columns, "especialidadAgrupamiento"));
        concurso.setInstLegal(text(row, columns, "instLegal"));
        concurso.setNroInst(text(row, columns, "nroInst"));
        concurso.setFecInst(date(row, columns, "fecInst"));
        concurso.setTomaRazon(date(row, columns, "tomaRazon"));
        concurso.setModificado(date(row, columns, "modificado"));
        concurso.setTitulo(text(row, columns, "titulo"));
        concurso.setCupof(text(row, columns, "cupof"));
        concurso.setIngresoAdmPub(text(row, columns, "ingresoAdmPub"));
        concurso.setAntigTotalFecha(text(row, columns, "antigTotalFecha"));
        concurso.setAdicPuesto(text(row, columns, "adicPuesto"));
        return concurso;
    }

    private static String claveUnica(Concurso concurso, Map<String, Integer> occurrences) {
        String base = String.join("|",
                safe(concurso.getReparticionCodigo()),
                safe(concurso.getNum()),
                safe(concurso.getCod()),
                safe(concurso.getCodCategoria()),
                safe(concurso.getEscalafon()));
        if (isBlank(concurso.getNum()) && isBlank(concurso.getCod())
                && isBlank(concurso.getCodCategoria()) && isBlank(concurso.getEscalafon())) {
            base = base + "|" + safe(concurso.getApellidoYNombre()) + "|" + safe(concurso.getDni());
        }
        int occurrence = occurrences.merge(base, 1, Integer::sum);
        String unique = occurrence == 1 ? base : base + "#" + occurrence;
        return sha256(unique);
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte current : digest) {
                hex.append(String.format("%02x", current));
            }
            return hex.toString();
        } catch (Exception exception) {
            throw new IllegalStateException("Cannot compute stable key", exception);
        }
    }

    private static int detectHeaderRow(Sheet sheet) {
        int first = sheet.getFirstRowNum();
        int last = Math.min(sheet.getLastRowNum(), first + HEADER_SCAN_LIMIT);
        int bestRow = -1;
        int bestScore = 0;
        for (int index = first; index <= last; index++) {
            Row row = sheet.getRow(index);
            if (row == null) {
                continue;
            }
            Map<String, Integer> columns = mapHeader(row);
            int score = columns.size();
            if (score > bestScore && columns.containsKey("num") && columns.containsKey("nombreCompleto")) {
                bestRow = index;
                bestScore = score;
            }
        }
        if (bestRow < 0) {
            throw ApiException.bad("Missing header row: Num and Apellido y Nombre are required");
        }
        return bestRow;
    }

    private static Map<String, Integer> mapHeader(Row header) {
        Map<String, Integer> columns = new LinkedHashMap<>();
        for (Cell cell : header) {
            String field = HEADER_ALIASES.get(normalizeHeader(FORMATTER.formatCellValue(cell)));
            if (field != null && !columns.containsKey(field)) {
                columns.put(field, cell.getColumnIndex());
            }
        }
        return columns;
    }

    private static void validateHeaders(Map<String, Integer> columns) {
        for (String required : REQUIRED_HEADERS) {
            if (!columns.containsKey(required)) {
                throw ApiException.bad("Missing required header: " + required);
            }
        }
    }

    private static boolean hasCargoData(Row row, Map<String, Integer> columns) {
        return !isBlank(text(row, columns, "num"))
                || !isBlank(text(row, columns, "cod"))
                || !isBlank(text(row, columns, "escalafon"))
                || !isBlank(text(row, columns, "codCategoria"))
                || !isBlank(text(row, columns, "categoria"))
                || !isBlank(text(row, columns, "nombreCompleto"))
                || !isBlank(text(row, columns, "dni"))
                || !isBlank(text(row, columns, "cuil"));
    }

    private static boolean blank(Row row) {
        for (Cell cell : row) {
            if (!FORMATTER.formatCellValue(cell).isBlank()) {
                return false;
            }
        }
        return true;
    }

    private static String text(Row row, Map<String, Integer> columns, String field) {
        Integer index = columns.get(field);
        if (index == null) {
            return null;
        }
        Cell cell = row.getCell(index, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
        if (cell == null) {
            return null;
        }
        String value = FORMATTER.formatCellValue(cell).trim().replaceAll("\\s+", " ");
        return value.isBlank() ? null : value;
    }

    private static LocalDate date(Row row, Map<String, Integer> columns, String field) {
        Integer index = columns.get(field);
        if (index == null) {
            return null;
        }
        Cell cell = row.getCell(index, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
        if (cell == null) {
            return null;
        }
        if (cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            try {
                LocalDateTime value = cell.getLocalDateTimeCellValue();
                return value == null ? null : value.toLocalDate();
            } catch (Exception ignored) {
                return null;
            }
        }
        return parseDate(FORMATTER.formatCellValue(cell).trim());
    }

    private static LocalDate parseDate(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim();
        for (DateTimeFormatter formatter : DATE_FORMATS) {
            try {
                return LocalDate.parse(value, formatter);
            } catch (Exception ignored) {
            }
        }
        // Algunas planillas agregan hora: "15/03/2024 00:00:00".
        String firstToken = value.split("\\s+")[0];
        if (!firstToken.equals(value)) {
            return parseDate(firstToken);
        }
        if (value.matches("\\d{1,6}(\\.\\d+)?")) {
            try {
                return DateUtil.getLocalDateTime(Double.parseDouble(value)).toLocalDate();
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    record Nombre(String limpio, boolean esVacante, String etiqueta) {
    }

    /**
     * Separa la etiqueta VACANTE del nombre para permitir búsquedas por coincidencia parcial.
     * Ejemplos: "VACANTE De RAMIREZ ELSA SUSANA" -> "RAMIREZ ELSA SUSANA";
     * "VACANTE De REQUERIMIENTO 2009" -> "REQUERIMIENTO 2009"; "VACANTE" -> null.
     */
    static Nombre normalizarNombre(String raw) {
        if (raw == null || raw.isBlank()) {
            return new Nombre(null, false, null);
        }
        String original = raw.trim().replaceAll("\\s+", " ");
        boolean esVacante = Normalizer.normalize(original, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toUpperCase(Locale.ROOT)
                .contains("VACANTE");
        String limpio = original
                .replaceAll("(?iu)\\bVACANTE\\b", " ")
                .replaceAll("^[\\s\\-–—:.,;]+", "")
                .replaceAll("(?iu)^DE\\s+", "")
                .replaceAll("\\s+", " ")
                .trim();
        return new Nombre(limpio.isBlank() ? null : limpio, esVacante, esVacante ? "VACANTE" : null);
    }

    private static String normalizeHeader(String value) {
        if (value == null) {
            return "";
        }
        return Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", " ")
                .trim()
                .replaceAll("\\s+", " ");
    }

    private static String safe(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static Map<String, String> headerAliases() {
        Map<String, String> aliases = new HashMap<>();
        for (String value : List.of("Num")) aliases.put(normalizeHeader(value), "num");
        for (String value : List.of("Cod")) aliases.put(normalizeHeader(value), "cod");
        for (String value : List.of("Escalafon", "Escalafón")) aliases.put(normalizeHeader(value), "escalafon");
        for (String value : List.of("Cod.1", "Cod 1", "Codigo", "Código", "Cod categoria", "Codigo categoria", "Código categoría")) {
            aliases.put(normalizeHeader(value), "codCategoria");
        }
        for (String value : List.of("Categoria", "Categoría")) aliases.put(normalizeHeader(value), "categoria");
        for (String value : List.of("Apellido y Nombre", "Apellido y Nombres", "Apellidos y Nombres",
                "Apellido Nombre", "Nombre Completo", "Ape y Nom", "Apell y Nomb")) {
            aliases.put(normalizeHeader(value), "nombreCompleto");
        }
        for (String value : List.of("DNI")) aliases.put(normalizeHeader(value), "dni");
        for (String value : List.of("Cuil", "CUIL")) aliases.put(normalizeHeader(value), "cuil");
        for (String value : List.of("Fec de Ingreso", "Fecha de Ingreso", "Fecha Ingreso")) {
            aliases.put(normalizeHeader(value), "fecIngreso");
        }
        for (String value : List.of("Fec de Egreso", "Fecha de Egreso", "Fecha Egreso")) {
            aliases.put(normalizeHeader(value), "fecEgreso");
        }
        for (String value : List.of("Sit de Revista", "Situacion de Revista", "Situación de Revista", "Situacion Revista")) {
            aliases.put(normalizeHeader(value), "sitRevista");
        }
        for (String value : List.of("Estado")) aliases.put(normalizeHeader(value), "estado");
        for (String value : List.of("Especialidad-Agrup.", "Especialidad Agrup.", "Especialidad Agrupamiento",
                "Especialidad Agrupacion", "Especialidad Agrupación")) {
            aliases.put(normalizeHeader(value), "especialidadAgrupamiento");
        }
        for (String value : List.of("Inst Legal", "Instrumento Legal")) {
            aliases.put(normalizeHeader(value), "instLegal");
        }
        for (String value : List.of("Nro de Inst", "Nro Inst", "Numero de Instrumento", "Número de Instrumento")) {
            aliases.put(normalizeHeader(value), "nroInst");
        }
        for (String value : List.of("Fec de Inst", "Fecha de Instrumento", "Fecha Instrumento")) {
            aliases.put(normalizeHeader(value), "fecInst");
        }
        for (String value : List.of("Toma de razon", "Toma de razón", "Toma Razon")) {
            aliases.put(normalizeHeader(value), "tomaRazon");
        }
        for (String value : List.of("Modificado")) aliases.put(normalizeHeader(value), "modificado");
        for (String value : List.of("Titulo", "Título")) aliases.put(normalizeHeader(value), "titulo");
        for (String value : List.of("CUPOF", "Cupof")) aliases.put(normalizeHeader(value), "cupof");
        for (String value : List.of("Ingreso Adm Pub", "Ingreso Adm. Pub.", "Ingreso Administracion Publica")) {
            aliases.put(normalizeHeader(value), "ingresoAdmPub");
        }
        for (String value : List.of("Antig Total a la fecha", "Antigüedad Total a la fecha",
                "Antiguedad Total a la fecha")) {
            aliases.put(normalizeHeader(value), "antigTotalFecha");
        }
        for (String value : List.of("Adic Puesto", "Adicional Puesto")) {
            aliases.put(normalizeHeader(value), "adicPuesto");
        }
        return aliases;
    }
}
