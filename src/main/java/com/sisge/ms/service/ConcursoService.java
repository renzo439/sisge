package com.sisge.ms.service;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.sisge.ms.dto.concurso.ConcursoDtos;
import com.sisge.ms.entity.Concurso;
import com.sisge.ms.entity.ConcursoImportacion;
import com.sisge.ms.exception.ApiException;
import com.sisge.ms.repository.ConcursoImportacionRepository;
import com.sisge.ms.repository.ConcursoRepository;
import com.sisge.ms.security.CurrentUser;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ConcursoService {
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter TIMESTAMP_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final String REPORT_HEADER = "Subdirección Provincial de Capital Humano";

    private final ConcursoRepository concursos;
    private final ConcursoImportacionRepository importaciones;
    private final ConcursoExcelParser parser;

    public ConcursoService(ConcursoRepository concursos, ConcursoExcelParser parser,
            ConcursoImportacionRepository importaciones) {
        this.concursos = concursos;
        this.parser = parser;
        this.importaciones = importaciones;
    }

    /**
     * Importa el Excel de forma idempotente: por cada clave estable inserta o actualiza los campos
     * base del Excel. Los datos extras manuales no se tocan.
     */
    @Transactional
    public ConcursoDtos.ResumenImportacion importar(MultipartFile file) {
        CurrentUser user = CurrentUser.get();
        user.requirePermission("CONCURSOS_IMPORTAR");
        validateUpload(file);
        ConcursoExcelParser.ParseResult parsed;
        try {
            parsed = parser.parse(file.getInputStream());
        } catch (IOException exception) {
            throw ApiException.bad("Cannot read upload");
        }

        List<Concurso> filas = parsed.filas();
        Map<String, Concurso> existentes = existingByKey(filas);

        int insertados = 0;
        int actualizados = 0;
        Instant now = Instant.now();
        for (Concurso fila : filas) {
            fila.setArchivoOrigen(file.getOriginalFilename());
            Concurso existente = existentes.get(fila.getClaveUnica());
            if (existente == null) {
                fila.setImportadoEn(now);
                concursos.save(fila);
                insertados++;
            } else {
                existente.aplicarBaseDesde(fila);
                actualizados++;
            }
        }

        List<ConcursoDtos.FilaOmitida> omitidas = parsed.omitidas().stream()
                .map(row -> new ConcursoDtos.FilaOmitida(row.fila(), row.motivo()))
                .toList();
        int totalFilas = filas.size() + omitidas.size();
        registrarImportacion(file.getOriginalFilename(), now, user, parsed.metadata(),
                totalFilas, insertados, actualizados, omitidas.size());
        return new ConcursoDtos.ResumenImportacion(
                file.getOriginalFilename(), now,
                parsed.metadata().modificadoEn(), parsed.metadata().modificadoPor(),
                totalFilas,
                insertados, actualizados, omitidas.size(), omitidas);
    }

    @Transactional(readOnly = true)
    public Optional<ConcursoDtos.UltimaImportacion> ultimaImportacion() {
        CurrentUser.get().requirePermission("CONCURSOS_IMPORTAR");
        return importaciones.findFirstByOrderByFechaImportacionDescIdDesc().map(this::toDto);
    }

    private void registrarImportacion(String archivo, Instant fecha, CurrentUser user,
            ConcursoExcelParser.ArchivoMetadata metadata, int totalFilas, int insertados,
            int actualizados, int omitidos) {
        ConcursoImportacion importacion = new ConcursoImportacion();
        importacion.setArchivoOrigen(archivo);
        importacion.setFechaImportacion(fecha);
        importacion.setUsuarioId(user.id());
        importacion.setUsuarioNombre(nombreUsuario(user));
        importacion.setArchivoModificadoEn(metadata.modificadoEn());
        importacion.setArchivoModificadoPor(metadata.modificadoPor());
        importacion.setTotalFilas(totalFilas);
        importacion.setInsertados(insertados);
        importacion.setActualizados(actualizados);
        importacion.setOmitidos(omitidos);
        importaciones.save(importacion);
    }

    private static String nombreUsuario(CurrentUser user) {
        String nombre = ((user.nombre() == null ? "" : user.nombre().trim()) + " "
                + (user.apellido() == null ? "" : user.apellido().trim())).trim();
        if (!nombre.isEmpty()) return nombre;
        if (hasText(user.username())) return user.username().trim();
        return user.email();
    }

    private ConcursoDtos.UltimaImportacion toDto(ConcursoImportacion importacion) {
        return new ConcursoDtos.UltimaImportacion(
                importacion.getId(), importacion.getArchivoOrigen(), importacion.getFechaImportacion(),
                importacion.getUsuarioNombre(), importacion.getArchivoModificadoEn(),
                importacion.getArchivoModificadoPor(), importacion.getTotalFilas(),
                importacion.getInsertados(), importacion.getActualizados(), importacion.getOmitidos());
    }

    @Transactional(readOnly = true)
    public Page<ConcursoDtos.Concurso> listar(String reparticion, String escalafon, String apellidoNombre, String q, Pageable pageable) {
        CurrentUser.get().requirePermission("CONCURSOS_VER");
        return concursos.findAll(filtrosSpecification(reparticion, escalafon, apellidoNombre, q), pageable)
                .map(this::toDto);
    }

    private static Specification<Concurso> filtrosSpecification(String reparticion, String escalafon,
            String apellidoNombre, String q) {
        Specification<Concurso> specification = (root, query, builder) -> builder.conjunction();
        if (hasText(reparticion)) {
            String like = like(reparticion);
            specification = specification.and((root, query, builder) -> builder.or(
                    builder.like(builder.lower(root.get("reparticionCodigo")), like),
                    builder.like(builder.lower(root.get("reparticionNombre")), like)));
        }
        if (hasText(escalafon)) {
            String like = like(escalafon);
            specification = specification.and((root, query, builder) ->
                    builder.like(builder.lower(root.get("escalafon")), like));
        }
        if (hasText(apellidoNombre)) {
            String like = like(apellidoNombre);
            specification = specification.and((root, query, builder) -> builder.or(
                    builder.like(builder.lower(root.get("apellidoYNombre")), like),
                    builder.like(builder.lower(root.get("nombreLimpio")), like)));
        }
        if (hasText(q)) {
            String like = like(q);
            specification = specification.and((root, query, builder) -> builder.or(
                    builder.like(builder.lower(root.get("nombreLimpio")), like),
                    builder.like(builder.lower(root.get("apellidoYNombre")), like),
                    builder.like(builder.lower(root.get("numeroExpediente")), like),
                    builder.like(builder.lower(root.get("estado")), like)));
        }
        return specification;
    }

    @Transactional(readOnly = true)
    public ConcursoDtos.Concurso obtener(Long id) {
        CurrentUser.get().requirePermission("CONCURSOS_VER");
        return toDto(find(id));
    }

    /** Actualiza solo los datos extras; los campos {@code null} conservan el valor previo. */
    @Transactional
    public ConcursoDtos.Concurso actualizarExtras(Long id, ConcursoDtos.ExtrasUpdate update) {
        CurrentUser.get().requirePermission("CONCURSOS_EDITAR");
        Concurso concurso = find(id);
        if (update.categoriaVacante() != null) concurso.setCategoriaVacante(blankToNull(update.categoriaVacante()));
        if (update.agrupamiento() != null) concurso.setAgrupamiento(blankToNull(update.agrupamiento()));
        if (update.unidadOrganizacionOrigen() != null) concurso.setUnidadOrganizacionOrigen(blankToNull(update.unidadOrganizacionOrigen()));
        if (update.categoriaSolicitada() != null) concurso.setCategoriaSolicitada(blankToNull(update.categoriaSolicitada()));
        if (update.ganador() != null) concurso.setGanador(blankToNull(update.ganador()));
        if (update.cuilExtra() != null) concurso.setCuilExtra(blankToNull(update.cuilExtra()));
        if (update.numeroExpediente() != null) concurso.setNumeroExpediente(blankToNull(update.numeroExpediente()));
        if (update.numeroResolucion() != null) concurso.setNumeroResolucion(blankToNull(update.numeroResolucion()));
        if (update.numeroActa() != null) concurso.setNumeroActa(blankToNull(update.numeroActa()));
        if (update.fechaLlamadoConcurso() != null) concurso.setFechaLlamadoConcurso(parseFecha(update.fechaLlamadoConcurso()));
        if (update.tieneLlamadoConcurso() != null) concurso.setTieneLlamadoConcurso(update.tieneLlamadoConcurso());
        concurso.setExtrasActualizadoEn(Instant.now());
        return toDto(concursos.save(concurso));
    }

    /**
     * Reporte PDF con todas las vacantes que tienen marcado el llamado a concurso y, además,
     * todas las filas que coincidan con los filtros indicados (aunque no tengan el tilde).
     */
    @Transactional(readOnly = true)
    public byte[] reporteVacantesConLlamadoPdf(String reparticion, String escalafon, String apellidoNombre, String q) {
        return generateReporteVacantesPdf(rowsForReporte(reparticion, escalafon, apellidoNombre, q),
                filtrosTexto(reparticion, escalafon, apellidoNombre, q));
    }

    /** Reporte Excel con la misma selección que el PDF de llamados a concurso. */
    @Transactional(readOnly = true)
    public byte[] reporteVacantesConLlamadoExcel(String reparticion, String escalafon, String apellidoNombre, String q) {
        return generateReporteVacantesExcel(rowsForReporte(reparticion, escalafon, apellidoNombre, q),
                filtrosTexto(reparticion, escalafon, apellidoNombre, q));
    }

    private List<Concurso> rowsForReporte(String reparticion, String escalafon, String apellidoNombre, String q) {
        CurrentUser.get().requirePermission("CONCURSOS_VER");
        Specification<Concurso> conLlamado = (root, query, builder) ->
                builder.isTrue(root.get("tieneLlamadoConcurso"));
        Specification<Concurso> specification = conLlamado;
        if (hasFilters(reparticion, escalafon, apellidoNombre, q)) {
            specification = conLlamado.or(filtrosSpecification(reparticion, escalafon, apellidoNombre, q));
        }
        return concursos.findAll(specification,
                Sort.by("reparticionNombre").ascending()
                        .and(Sort.by("escalafon").ascending())
                        .and(Sort.by("categoria").ascending())
                        .and(Sort.by("id").ascending()));
    }

    private Map<String, Concurso> existingByKey(List<Concurso> filas) {
        Set<String> claves = filas.stream()
                .map(Concurso::getClaveUnica)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (claves.isEmpty()) {
            return new LinkedHashMap<>();
        }
        return concursos.findByClaveUnicaIn(claves).stream()
                .collect(Collectors.toMap(Concurso::getClaveUnica, Function.identity(), (first, ignored) -> first));
    }

    private Concurso find(Long id) {
        return concursos.findById(id).orElseThrow(() -> ApiException.notFound("Concurso not found"));
    }

    private static void validateUpload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.bad("File is empty");
        }
        String filename = file.getOriginalFilename();
        String lower = filename == null ? "" : filename.toLowerCase(Locale.ROOT);
        if (!lower.endsWith(".xlsx") && !lower.endsWith(".xls")) {
            throw ApiException.bad("Only .xls or .xlsx files are accepted");
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static boolean hasFilters(String reparticion, String escalafon, String apellidoNombre, String q) {
        return hasText(reparticion) || hasText(escalafon) || hasText(apellidoNombre) || hasText(q);
    }

    private static String filtrosTexto(String reparticion, String escalafon, String apellidoNombre, String q) {
        List<String> partes = new ArrayList<>();
        if (hasText(reparticion)) partes.add("Repartición: " + reparticion.trim());
        if (hasText(escalafon)) partes.add("Escalafón: " + escalafon.trim());
        if (hasText(apellidoNombre)) partes.add("Apellido y nombre: " + apellidoNombre.trim());
        if (hasText(q)) partes.add("Búsqueda: " + q.trim());
        return partes.isEmpty() ? null : String.join("   |   ", partes);
    }

    private static String like(String value) {
        return "%" + value.trim().toLowerCase(Locale.ROOT) + "%";
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static LocalDate parseFecha(String value) {
        String text = value == null ? "" : value.trim();
        if (text.isEmpty()) return null;
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException exception) {
            throw ApiException.bad("fechaLlamadoConcurso must use format yyyy-MM-dd");
        }
    }

    private byte[] generateReporteVacantesPdf(List<Concurso> rows, String filtros) {
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4.rotate(), 24, 24, 24, 36);
            PdfWriter.getInstance(document, output);
            document.open();

            Font institutionFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 15);
            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12);
            Font metaFont = FontFactory.getFont(FontFactory.HELVETICA, 8);
            Font headerFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 7);
            Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 7);

            Paragraph institution = new Paragraph(REPORT_HEADER, institutionFont);
            institution.setAlignment(Element.ALIGN_CENTER);
            document.add(institution);

            Paragraph title = new Paragraph("Reporte de vacantes y llamados a concurso", titleFont);
            title.setAlignment(Element.ALIGN_CENTER);
            title.setSpacingAfter(4f);
            document.add(title);

            Paragraph meta = new Paragraph("Generado: "
                    + Instant.now().atZone(ZoneOffset.UTC).format(TIMESTAMP_FORMAT)
                    + " UTC   |   Registros: " + rows.size(), metaFont);
            meta.setAlignment(Element.ALIGN_CENTER);
            meta.setSpacingAfter(filtros == null ? 10f : 2f);
            document.add(meta);

            if (filtros != null) {
                Paragraph filtrosParagraph = new Paragraph("Filtros: " + filtros, metaFont);
                filtrosParagraph.setAlignment(Element.ALIGN_CENTER);
                filtrosParagraph.setSpacingAfter(10f);
                document.add(filtrosParagraph);
            }

            if (rows.isEmpty()) {
                Paragraph empty = new Paragraph("No hay vacantes con llamado a concurso ni registros que coincidan con los filtros.", metaFont);
                empty.setAlignment(Element.ALIGN_CENTER);
                document.add(empty);
            } else {
                PdfPTable table = new PdfPTable(new float[] {
                        4.5f, 2.2f, 2.8f, 2.2f, 2.2f, 2.2f, 2.2f, 4.2f, 2.5f, 2.5f, 3.5f, 2.5f});
                table.setWidthPercentage(100);
                table.setHeaderRows(1);
                addCell(table, "Repartición", headerFont, true);
                addCell(table, "Escalafón", headerFont, true);
                addCell(table, "Categoría cargo", headerFont, true);
                addCell(table, "N° Resolución", headerFont, true);
                addCell(table, "N° Acta", headerFont, true);
                addCell(table, "Fecha llamado", headerFont, true);
                addCell(table, "N° Expediente", headerFont, true);
                addCell(table, "Apellido y nombre de la vacante", headerFont, true);
                addCell(table, "Categoría vacante", headerFont, true);
                addCell(table, "Categoría solicitada", headerFont, true);
                addCell(table, "Ganador", headerFont, true);
                addCell(table, "CUIL", headerFont, true);
                for (Concurso row : rows) {
                    addCell(table, text(reparticion(row)), bodyFont, false);
                    addCell(table, text(row.getEscalafon()), bodyFont, false);
                    addCell(table, text(row.getCategoria()), bodyFont, false);
                    addCell(table, text(row.getNumeroResolucion()), bodyFont, false);
                    addCell(table, text(row.getNumeroActa()), bodyFont, false);
                    addCell(table, format(row.getFechaLlamadoConcurso()), bodyFont, false);
                    addCell(table, text(row.getNumeroExpediente()), bodyFont, false);
                    addCell(table, text(row.getApellidoYNombre()), bodyFont, false);
                    addCell(table, text(row.getCategoriaVacante()), bodyFont, false);
                    addCell(table, text(row.getCategoriaSolicitada()), bodyFont, false);
                    addCell(table, text(row.getGanador()), bodyFont, false);
                    addCell(table, text(cuilReporte(row)), bodyFont, false);
                }
                document.add(table);
            }

            document.close();
            return output.toByteArray();
        } catch (Exception exception) {
            throw new IllegalStateException("No se pudo generar el reporte PDF de concursos", exception);
        }
    }

    private byte[] generateReporteVacantesExcel(List<Concurso> rows, String filtros) {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Llamados a concurso");

            CellStyle headerStyle = workbook.createCellStyle();
            org.apache.poi.ss.usermodel.Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            int rowIndex = 0;
            sheet.createRow(rowIndex++).createCell(0).setCellValue(REPORT_HEADER);
            sheet.createRow(rowIndex++).createCell(0).setCellValue("Reporte de vacantes y llamados a concurso");
            sheet.createRow(rowIndex++).createCell(0).setCellValue("Generado: "
                    + Instant.now().atZone(ZoneOffset.UTC).format(TIMESTAMP_FORMAT) + " UTC   |   Registros: " + rows.size());
            if (filtros != null) {
                sheet.createRow(rowIndex++).createCell(0).setCellValue("Filtros: " + filtros);
            }
            rowIndex++; // fila en blanco antes de la tabla

            String[] headers = {
                    "Repartición", "Escalafón", "Categoría cargo", "N° Resolución", "N° Acta",
                    "Fecha llamado", "N° Expediente", "Apellido y nombre de la vacante",
                    "Categoría vacante", "Categoría solicitada", "Ganador", "CUIL"};
            Row header = sheet.createRow(rowIndex++);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = header.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            if (rows.isEmpty()) {
                sheet.createRow(rowIndex).createCell(0)
                        .setCellValue("No hay vacantes con llamado a concurso ni registros que coincidan con los filtros.");
            } else {
                for (Concurso row : rows) {
                    Row excelRow = sheet.createRow(rowIndex++);
                    int col = 0;
                    excelRow.createCell(col++).setCellValue(text(reparticion(row)));
                    excelRow.createCell(col++).setCellValue(text(row.getEscalafon()));
                    excelRow.createCell(col++).setCellValue(text(row.getCategoria()));
                    excelRow.createCell(col++).setCellValue(text(row.getNumeroResolucion()));
                    excelRow.createCell(col++).setCellValue(text(row.getNumeroActa()));
                    excelRow.createCell(col++).setCellValue(format(row.getFechaLlamadoConcurso()));
                    excelRow.createCell(col++).setCellValue(text(row.getNumeroExpediente()));
                    excelRow.createCell(col++).setCellValue(text(row.getApellidoYNombre()));
                    excelRow.createCell(col++).setCellValue(text(row.getCategoriaVacante()));
                    excelRow.createCell(col++).setCellValue(text(row.getCategoriaSolicitada()));
                    excelRow.createCell(col++).setCellValue(text(row.getGanador()));
                    excelRow.createCell(col).setCellValue(text(cuilReporte(row)));
                }
            }

            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
            }
            workbook.write(output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("No se pudo generar el reporte Excel de concursos", exception);
        }
    }

    private void addCell(PdfPTable table, String value, Font font, boolean header) {
        PdfPCell cell = new PdfPCell(new Phrase(value == null ? "" : value, font));
        cell.setPadding(4f);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        if (header) cell.setBackgroundColor(Color.LIGHT_GRAY);
        table.addCell(cell);
    }

    private static String reparticion(Concurso row) {
        if (row.getReparticionNombre() != null && !row.getReparticionNombre().isBlank()) {
            return row.getReparticionNombre();
        }
        return text(row.getReparticionCodigo());
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }

    private static String format(LocalDate date) {
        return date == null ? "" : date.format(DATE_FORMAT);
    }

    private static String cuilReporte(Concurso row) {
        if (hasText(row.getCuilExtra())) return row.getCuilExtra();
        return text(row.getCuil());
    }

    private ConcursoDtos.Concurso toDto(Concurso value) {
        return new ConcursoDtos.Concurso(
                value.getId(), value.getClaveUnica(),
                value.getReparticionCodigo(), value.getReparticionNombre(),
                value.getNum(), value.getCod(), value.getEscalafon(),
                value.getCodCategoria(), value.getCategoria(),
                value.getApellidoYNombre(), value.getNombreLimpio(), value.getEtiquetaVacante(), value.isEsVacante(),
                value.getDni(), value.getCuil(), value.getFecIngreso(), value.getFecEgreso(),
                value.getSitRevista(), value.getEstado(), value.getEspecialidadAgrupamiento(),
                value.getInstLegal(), value.getNroInst(), value.getFecInst(), value.getTomaRazon(), value.getModificado(),
                value.getTitulo(), value.getCupof(), value.getIngresoAdmPub(), value.getAntigTotalFecha(), value.getAdicPuesto(),
                value.getFilaOrigen(), value.getArchivoOrigen(), value.getImportadoEn(), value.getActualizadoEn(),
                new ConcursoDtos.DatosExtras(
                        value.getCategoriaVacante(), value.getAgrupamiento(), value.getUnidadOrganizacionOrigen(),
                        value.getCategoriaSolicitada(), value.getGanador(), value.getCuilExtra(), value.getNumeroExpediente(),
                        value.getNumeroResolucion(), value.getNumeroActa(), value.getFechaLlamadoConcurso(),
                        value.isTieneLlamadoConcurso(), value.getExtrasActualizadoEn()));
    }
}
