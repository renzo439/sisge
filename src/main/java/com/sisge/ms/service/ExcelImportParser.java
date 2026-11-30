package com.sisge.ms.service;

import com.sisge.ms.entity.ImportacionReemplazante;
import com.sisge.ms.exception.ApiException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.xml.parsers.SAXParserFactory;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.xssf.eventusermodel.ReadOnlySharedStringsTable;
import org.apache.poi.xssf.eventusermodel.XSSFReader;
import org.apache.poi.xssf.eventusermodel.XSSFSheetXMLHandler;
import org.apache.poi.xssf.eventusermodel.XSSFSheetXMLHandler.SheetContentsHandler;
import org.apache.poi.xssf.usermodel.XSSFComment;
import org.springframework.stereotype.Component;
import org.xml.sax.InputSource;
import org.xml.sax.XMLReader;

@Component
public class ExcelImportParser {
    private static final List<String> HEADERS = List.of(
            "Reemplazante", "CUIL", "Categoria", "Instr.Legal", "Periodo Desde", "Periodo Hasta",
            "A pagar", "A deuda", "Titular", "Categoria", "Licencia Desde", "Licencia Hasta",
            "Cantidad dias", "Tipo de Licencia");
    private static final List<String> HISTORICAL_HEADERS = List.of("Hospital", "UDEO");

    public record HistoricalRow(String hospital, String udeo, ImportacionReemplazante reemplazante) {
    }

    public List<ImportacionReemplazante> parse(InputStream input) {
        return parseRows(input, false).stream().map(ParsedRow::reemplazante).toList();
    }

    public List<HistoricalRow> parseHistorical(InputStream input) {
        return parseRows(input, true).stream()
                .map(row -> new HistoricalRow(row.hospital(), row.udeo(), row.reemplazante()))
                .toList();
    }

    private List<ParsedRow> parseRows(InputStream input, boolean historical) {
        StreamingRowsHandler rows = new StreamingRowsHandler(historical);
        Path temp = null;
        try {
            temp = Files.createTempFile("sisge-import-", ".xlsx");
            try (InputStream source = input) {
                Files.copy(source, temp, StandardCopyOption.REPLACE_EXISTING);
            }
            try (OPCPackage pkg = OPCPackage.open(temp.toFile())) {
                XSSFReader reader = new XSSFReader(pkg);
                Iterator<InputStream> sheets = reader.getSheetsData();
                if (!sheets.hasNext()) {
                    throw ApiException.bad("The workbook is empty");
                }
                try (InputStream sheet = sheets.next()) {
                    SAXParserFactory factory = SAXParserFactory.newInstance();
                    factory.setNamespaceAware(true);
                    XMLReader xmlReader = factory.newSAXParser().getXMLReader();
                    XSSFSheetXMLHandler handler = new XSSFSheetXMLHandler(
                            reader.getStylesTable(), null, new ReadOnlySharedStringsTable(pkg), rows,
                            new DataFormatter(), false);
                    xmlReader.setContentHandler(handler);
                    xmlReader.parse(new InputSource(sheet));
                }
            }
        } catch (ApiException exception) {
            throw exception;
        } catch (Exception exception) {
            ApiException apiException = findApiException(exception);
            if (apiException != null) {
                throw apiException;
            }
            throw ApiException.bad("Unreadable .xlsx workbook");
        } finally {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (Exception ignored) {
                }
            }
        }
        return rows.result();
    }

    private static ApiException findApiException(Throwable error) {
        Throwable current = error;
        while (current != null) {
            if (current instanceof ApiException apiException) {
                return apiException;
            }
            current = current.getCause();
        }
        return null;
    }

    private final class StreamingRowsHandler implements SheetContentsHandler {
        private final boolean historical;
        private final Map<String, Integer> columns = new HashMap<>();
        private final List<ParsedRow> parsed = new ArrayList<>();
        private Map<Integer, String> current = new LinkedHashMap<>();
        private ApiException failure;
        private int physicalRows;

        private StreamingRowsHandler(boolean historical) {
            this.historical = historical;
        }

        @Override
        public void startRow(int rowNum) {
            current = new LinkedHashMap<>();
        }

        @Override
        public void endRow(int rowNum) {
            if (failure != null) {
                return;
            }
            if (!current.isEmpty()) {
                physicalRows++;
            }
            if (columns.isEmpty()) {
                if (!blank(current)) {
                    columns.putAll(validatedColumns(current));
                }
                return;
            }
            if (blank(current)) {
                return;
            }
            try {
                ImportacionReemplazante reemplazante = replacement(current, columns, rowNum + 1);
                String hospital = historical ? value(current, columns, "Hospital") : null;
                String udeo = historical ? value(current, columns, "UDEO") : null;
                if (historical && (hospital == null || hospital.isBlank() || udeo == null || udeo.isBlank())) {
                    throw ApiException.bad("Hospital and UDEO are required for every historical row");
                }
                parsed.add(new ParsedRow(hospital, udeo, reemplazante));
            } catch (ApiException exception) {
                failure = exception;
                throw exception;
            }
        }

        @Override
        public void cell(String cellReference, String formattedValue, XSSFComment comment) {
            current.put(columnIndex(cellReference), formattedValue == null ? "" : formattedValue.trim());
        }

        private List<ParsedRow> result() {
            if (physicalRows < 2) {
                throw ApiException.bad("The workbook is empty");
            }
            if (parsed.isEmpty()) {
                throw ApiException.bad("The workbook has no data rows");
            }
            return parsed;
        }

        private Map<String, Integer> validatedColumns(Map<Integer, String> header) {
            Map<String, Integer> mapped = columns(header);
            List<String> requiredHeaders = new ArrayList<>(HEADERS);
            if (historical) {
                requiredHeaders.addAll(HISTORICAL_HEADERS);
            }
            for (String requiredHeader : requiredHeaders) {
                if (!mapped.containsKey(requiredHeader)) {
                    throw ApiException.bad("Missing required header: " + requiredHeader);
                }
            }
            if (!mapped.containsKey("Categoria.1")) {
                throw ApiException.bad("Missing required header: Categoria (second column)");
            }
            return mapped;
        }
    }

    private static int columnIndex(String cellReference) {
        int index = 0;
        for (int position = 0; position < cellReference.length(); position++) {
            char character = Character.toUpperCase(cellReference.charAt(position));
            if (character < 'A' || character > 'Z') {
                break;
            }
            index = index * 26 + character - 'A' + 1;
        }
        return index - 1;
    }

    private static Map<String, Integer> columns(Map<Integer, String> header) {
        Map<String, Integer> columns = new HashMap<>();
        for (Map.Entry<Integer, String> entry : header.entrySet()) {
            String name = entry.getValue();
            if ("Categoria".equals(name) && columns.containsKey(name)) {
                name = "Categoria.1";
            }
            columns.put(name, entry.getKey());
        }
        return columns;
    }

    private static boolean blank(Map<Integer, String> values) {
        return values.values().stream().allMatch(String::isBlank);
    }

    private static ImportacionReemplazante replacement(Map<Integer, String> cells, Map<String, Integer> columns, int sourceRow) {
        ImportacionReemplazante replacement = new ImportacionReemplazante();
        replacement.setFilaOrigen(sourceRow);
        replacement.setReemplazante(value(cells, columns, "Reemplazante"));
        replacement.setCuil(value(cells, columns, "CUIL"));
        replacement.setCategoriaReemplazante(value(cells, columns, "Categoria"));
        replacement.setInstrumentoLegal(value(cells, columns, "Instr.Legal"));
        replacement.setPeriodoDesde(date(value(cells, columns, "Periodo Desde")));
        replacement.setPeriodoHasta(date(value(cells, columns, "Periodo Hasta")));
        replacement.setAPagar(money(value(cells, columns, "A pagar")));
        replacement.setADeuda(money(value(cells, columns, "A deuda")));
        replacement.setTitular(value(cells, columns, "Titular"));
        replacement.setCategoriaTitular(value(cells, columns, "Categoria.1"));
        replacement.setLicenciaDesde(date(value(cells, columns, "Licencia Desde")));
        replacement.setLicenciaHasta(date(value(cells, columns, "Licencia Hasta")));
        replacement.setCantidadDias(integer(value(cells, columns, "Cantidad dias")));
        replacement.setTipoLicenciaExcel(value(cells, columns, "Tipo de Licencia"));
        replacement.setErrores(validate(replacement));
        return replacement;
    }

    private static String value(Map<Integer, String> cells, Map<String, Integer> columns, String header) {
        Integer index = columns.get(header);
        return index == null ? null : cells.get(index);
    }

    private static LocalDate date(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String text = value.trim();
        try {
            return LocalDate.parse(text);
        } catch (Exception ignored) {
        }
        try {
            return LocalDate.parse(text, DateTimeFormatter.ofPattern("d/M/uuuu"));
        } catch (Exception ignored) {
        }
        try {
            return LocalDate.parse(text, DateTimeFormatter.ofPattern("d/M/uu"));
        } catch (Exception ignored) {
        }
        if (text.matches("\\d{1,6}(\\.\\d+)?")) {
            try {
                return DateUtil.getLocalDateTime(Double.parseDouble(text)).toLocalDate();
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private static BigDecimal money(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            String normalized = value.replaceAll("[^0-9,.-]", "");
            int comma = normalized.lastIndexOf(',');
            int dot = normalized.lastIndexOf('.');
            if (comma >= 0 && dot >= 0) {
                normalized = comma > dot ? normalized.replace(".", "").replace(",", ".") : normalized.replace(",", "");
            } else if (comma >= 0) {
                normalized = normalized.replace(",", ".");
            } else if (dot >= 0 && normalized.length() - dot - 1 != 2) {
                normalized = normalized.replace(".", "");
            }
            return new BigDecimal(normalized);
        } catch (Exception exception) {
            return null;
        }
    }

    private static Integer integer(String value) {
        try {
            return value == null || value.isBlank() ? null : new BigDecimal(value.replace(",", ".")).intValueExact();
        } catch (Exception exception) {
            return null;
        }
    }

    public static String validate(ImportacionReemplazante replacement) {
        List<String> errors = new ArrayList<>();
        if (replacement.getReemplazante() == null || replacement.getReemplazante().isBlank()) {
            errors.add("reemplazante:REQUIRED");
        }
        if (!validCuil(replacement.getCuil())) {
            errors.add("cuil:INVALID");
        }
        if (replacement.getPeriodoDesde() == null || replacement.getPeriodoHasta() == null) {
            errors.add("periodo:INVALID_DATE");
        } else if (replacement.getPeriodoDesde().isAfter(replacement.getPeriodoHasta())) {
            errors.add("periodo:INVALID_RANGE");
        }
        if (replacement.getLicenciaDesde() != null && replacement.getLicenciaHasta() != null
                && replacement.getLicenciaDesde().isAfter(replacement.getLicenciaHasta())) {
            errors.add("licencia:INVALID_RANGE");
        }
        if (replacement.getCantidadDias() != null && replacement.getCantidadDias() < 0) {
            errors.add("cantidadDias:INVALID");
        }
        return String.join(";", errors);
    }

    private static boolean validCuil(String value) {
        if (value == null) {
            return false;
        }
        String cuil = value.replaceAll("\\D", "");
        if (!cuil.matches("\\d{11}")) {
            return false;
        }
        int[] weights = {5, 4, 3, 2, 7, 6, 5, 4, 3, 2};
        int total = 0;
        for (int index = 0; index < 10; index++) {
            total += (cuil.charAt(index) - '0') * weights[index];
        }
        int check = 11 - (total % 11);
        if (check == 11) {
            check = 0;
        } else if (check == 10) {
            check = 9;
        }
        return check == cuil.charAt(10) - '0';
    }

    private record ParsedRow(String hospital, String udeo, ImportacionReemplazante reemplazante) {
    }
}
