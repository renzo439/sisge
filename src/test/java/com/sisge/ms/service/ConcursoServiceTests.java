package com.sisge.ms.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.sisge.ms.dto.concurso.ConcursoDtos;
import com.sisge.ms.entity.Concurso;
import com.sisge.ms.entity.ConcursoImportacion;
import com.sisge.ms.exception.ApiException;
import com.sisge.ms.repository.ConcursoImportacionRepository;
import com.sisge.ms.repository.ConcursoRepository;
import com.sisge.ms.security.CurrentUser;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.multipart.MultipartFile;

@ExtendWith(MockitoExtension.class)
class ConcursoServiceTests {
    @Mock
    private ConcursoRepository repository;
    @Mock
    private ConcursoImportacionRepository importaciones;
    @Mock
    private ConcursoExcelParser parser;

    @BeforeEach
    void authenticate() {
        CurrentUser user = new CurrentUser(1L, "admin@example.com",
                Set.of("CONCURSOS_VER", "CONCURSOS_IMPORTAR", "CONCURSOS_EDITAR"), Map.of(), true);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void insertsNewRowsFromExcel() throws Exception {
        Concurso parsed = parsed("abc", "PEREZ JUAN");
        when(parser.parse(any())).thenReturn(new ConcursoExcelParser.ParseResult(List.of(parsed), List.of(),
                new ConcursoExcelParser.ArchivoMetadata("Oficina de Concursos", Instant.parse("2026-01-02T03:04:05Z"))));
        when(repository.findByClaveUnicaIn(any())).thenReturn(List.of());
        when(repository.save(any(Concurso.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ConcursoDtos.ResumenImportacion result = new ConcursoService(repository, parser, importaciones).importar(file());

        assertEquals(1, result.totalFilas());
        assertEquals(1, result.insertados());
        assertEquals(0, result.actualizados());
        assertEquals(0, result.omitidos());
        assertEquals("Oficina de Concursos", result.archivoModificadoPor());
        assertEquals(Instant.parse("2026-01-02T03:04:05Z"), result.archivoModificadoEn());
        verify(repository).save(parsed);

        ArgumentCaptor<ConcursoImportacion> captor = ArgumentCaptor.forClass(ConcursoImportacion.class);
        verify(importaciones).save(captor.capture());
        ConcursoImportacion importacion = captor.getValue();
        assertEquals("admin@example.com", importacion.getUsuarioNombre());
        assertEquals(1L, importacion.getUsuarioId());
        assertEquals("Nominado_R.xlsx", importacion.getArchivoOrigen());
        assertEquals(1, importacion.getTotalFilas());
        assertEquals(1, importacion.getInsertados());
        assertEquals("Oficina de Concursos", importacion.getArchivoModificadoPor());
        assertEquals(Instant.parse("2026-01-02T03:04:05Z"), importacion.getArchivoModificadoEn());
    }

    @Test
    void returnsLastImportSummary() {
        ConcursoImportacion importacion = new ConcursoImportacion();
        importacion.setArchivoOrigen("Nominado_R.xlsx");
        importacion.setFechaImportacion(Instant.parse("2026-01-03T10:00:00Z"));
        importacion.setUsuarioNombre("Ana Pérez");
        importacion.setArchivoModificadoPor("Oficina de Concursos");
        importacion.setArchivoModificadoEn(Instant.parse("2026-01-02T03:04:05Z"));
        importacion.setTotalFilas(10);
        importacion.setInsertados(7);
        importacion.setActualizados(2);
        importacion.setOmitidos(1);
        when(importaciones.findFirstByOrderByFechaImportacionDescIdDesc()).thenReturn(Optional.of(importacion));

        ConcursoDtos.UltimaImportacion result = new ConcursoService(repository, parser, importaciones)
                .ultimaImportacion().orElseThrow();

        assertEquals("Nominado_R.xlsx", result.archivoOrigen());
        assertEquals(Instant.parse("2026-01-03T10:00:00Z"), result.fecha());
        assertEquals("Ana Pérez", result.usuario());
        assertEquals("Oficina de Concursos", result.archivoModificadoPor());
        assertEquals(10, result.totalFilas());
        assertEquals(7, result.insertados());
        assertEquals(2, result.actualizados());
        assertEquals(1, result.omitidos());
    }

    @Test
    void updatesBaseFieldsButPreservesManualExtrasOnReimport() throws Exception {
        Concurso existing = parsed("abc", "VACANTE De RAMIREZ ELSA SUSANA");
        existing.setEstado("VACANTE");
        existing.setGanador("RAMIREZ ELSA SUSANA");
        existing.setNumeroExpediente("123-2025-0");
        existing.setCategoriaSolicitada("ENFERMERO");
        existing.setNumeroResolucion("RES-2025-10");
        existing.setNumeroActa("ACTA-7");
        existing.setFechaLlamadoConcurso(LocalDate.of(2025, 2, 20));
        existing.setTieneLlamadoConcurso(true);

        Concurso incoming = parsed("abc", "PEREZ JUAN");
        incoming.setEstado("TITULAR");
        incoming.setFecIngreso(LocalDate.of(2025, 1, 10));

        when(parser.parse(any())).thenReturn(new ConcursoExcelParser.ParseResult(List.of(incoming), List.of()));
        when(repository.findByClaveUnicaIn(any())).thenReturn(List.of(existing));

        ConcursoDtos.ResumenImportacion result = new ConcursoService(repository, parser, importaciones).importar(file());

        assertEquals(0, result.insertados());
        assertEquals(1, result.actualizados());
        assertEquals("TITULAR", existing.getEstado());
        assertEquals("PEREZ JUAN", existing.getApellidoYNombre());
        assertEquals(LocalDate.of(2025, 1, 10), existing.getFecIngreso());
        assertEquals("RAMIREZ ELSA SUSANA", existing.getGanador());
        assertEquals("123-2025-0", existing.getNumeroExpediente());
        assertEquals("ENFERMERO", existing.getCategoriaSolicitada());
        assertEquals("RES-2025-10", existing.getNumeroResolucion());
        assertEquals("ACTA-7", existing.getNumeroActa());
        assertEquals(LocalDate.of(2025, 2, 20), existing.getFechaLlamadoConcurso());
        assertTrue(existing.isTieneLlamadoConcurso());
        verify(repository, never()).save(any(Concurso.class));
    }

    @Test
    void updatesOnlyManualExtras() {
        Concurso existing = parsed("abc", "PEREZ JUAN");
        when(repository.findById(7L)).thenReturn(Optional.of(existing));
        when(repository.save(any(Concurso.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ConcursoDtos.Concurso result = new ConcursoService(repository, parser, importaciones).actualizarExtras(7L,
                new ConcursoDtos.ExtrasUpdate("CAT-VAC", "AGR", "ORIGEN", "CAT-SOL", "GANADOR", "20123456789", "45-2026-1",
                        "RES-2026-45", "ACTA-12", "2026-03-15", true));

        assertEquals("CAT-VAC", result.datosExtras().categoriaVacante());
        assertEquals("AGR", result.datosExtras().agrupamiento());
        assertEquals("ORIGEN", result.datosExtras().unidadOrganizacionOrigen());
        assertEquals("CAT-SOL", result.datosExtras().categoriaSolicitada());
        assertEquals("GANADOR", result.datosExtras().ganador());
        assertEquals("20123456789", result.datosExtras().cuilExtra());
        assertEquals("45-2026-1", result.datosExtras().numeroExpediente());
        assertEquals("RES-2026-45", result.datosExtras().numeroResolucion());
        assertEquals("ACTA-12", result.datosExtras().numeroActa());
        assertEquals(LocalDate.of(2026, 3, 15), result.datosExtras().fechaLlamadoConcurso());
        assertTrue(result.datosExtras().tieneLlamadoConcurso());
        assertNotNull(result.datosExtras().actualizadoEn());
        assertEquals("PEREZ JUAN", result.apellidoYNombre());
    }

    @Test
    void clearsCalledDateAndKeepsUnsetFieldsWhenOnlyTheCheckChanges() {
        Concurso existing = parsed("abc", "PEREZ JUAN");
        existing.setFechaLlamadoConcurso(LocalDate.of(2026, 3, 15));
        existing.setTieneLlamadoConcurso(true);
        existing.setNumeroResolucion("RES-1");
        when(repository.findById(7L)).thenReturn(Optional.of(existing));
        when(repository.save(any(Concurso.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ConcursoDtos.Concurso result = new ConcursoService(repository, parser, importaciones).actualizarExtras(7L,
                new ConcursoDtos.ExtrasUpdate(null, null, null, null, null, null, null,
                        null, null, "", false));

        assertNull(result.datosExtras().fechaLlamadoConcurso());
        assertFalse(result.datosExtras().tieneLlamadoConcurso());
        assertEquals("RES-1", result.datosExtras().numeroResolucion());
    }

    @Test
    void rejectsInvalidCalledDate() {
        when(repository.findById(7L)).thenReturn(Optional.of(parsed("abc", "PEREZ JUAN")));

        ApiException exception = assertThrows(ApiException.class,
                () -> new ConcursoService(repository, parser, importaciones).actualizarExtras(7L,
                        new ConcursoDtos.ExtrasUpdate(null, null, null, null, null, null, null,
                                null, null, "2026-02-31", null)));

        assertEquals(HttpStatus.BAD_REQUEST, exception.status());
    }

    @Test
    void generatesPdfForVacanciesWithCalledConcurso() {
        Concurso row = parsed("abc", "VACANTE De PEREZ JUAN");
        row.setNumeroResolucion("RES-2026-45");
        row.setNumeroActa("ACTA-12");
        row.setFechaLlamadoConcurso(LocalDate.of(2026, 3, 15));
        row.setTieneLlamadoConcurso(true);
        when(repository.findAll(any(Specification.class), any(Sort.class))).thenReturn(List.of(row));

        byte[] pdf = new ConcursoService(repository, parser, importaciones)
                .reporteVacantesConLlamadoPdf(null, null, null, null);

        assertEquals("%PDF-", new String(pdf, 0, 5, StandardCharsets.US_ASCII));
        assertTrue(pdf.length > 500);
        verify(repository).findAll(any(Specification.class), any(Sort.class));
    }

    @Test
    void generatesPdfWithCalledVacanciesAndFilteredRows() {
        Concurso called = parsed("abc", "VACANTE De PEREZ JUAN");
        called.setTieneLlamadoConcurso(true);
        Concurso filtered = parsed("def", "VACANTE De GOMEZ ANA");
        when(repository.findAll(any(Specification.class), any(Sort.class))).thenReturn(List.of(called, filtered));

        byte[] pdf = new ConcursoService(repository, parser, importaciones)
                .reporteVacantesConLlamadoPdf("HOSPITAL CENTRAL", null, null, null);

        assertEquals("%PDF-", new String(pdf, 0, 5, StandardCharsets.US_ASCII));
        assertTrue(pdf.length > 500);
        verify(repository).findAll(any(Specification.class), any(Sort.class));
    }

    @Test
    void generatesPdfEvenWhenThereAreNoCalledVacancies() {
        when(repository.findAll(any(Specification.class), any(Sort.class))).thenReturn(List.of());

        byte[] pdf = new ConcursoService(repository, parser, importaciones)
                .reporteVacantesConLlamadoPdf(null, null, null, null);

        assertEquals("%PDF-", new String(pdf, 0, 5, StandardCharsets.US_ASCII));
        assertTrue(pdf.length > 500);
    }

    @Test
    void generatesExcelForVacanciesWithCalledConcurso() throws Exception {
        Concurso row = parsed("abc", "VACANTE De PEREZ JUAN");
        row.setNumeroResolucion("RES-2026-45");
        row.setNumeroActa("ACTA-12");
        row.setFechaLlamadoConcurso(LocalDate.of(2026, 3, 15));
        row.setNumeroExpediente("45-2026-1");
        row.setCategoriaVacante("ENFERMERO");
        row.setCategoriaSolicitada("LICENCIADO");
        row.setGanador("PEREZ JUAN");
        row.setCuilExtra("20123456789");
        row.setTieneLlamadoConcurso(true);
        when(repository.findAll(any(Specification.class), any(Sort.class))).thenReturn(List.of(row));

        byte[] excel = new ConcursoService(repository, parser, importaciones)
                .reporteVacantesConLlamadoExcel(null, null, null, null);

        assertTrue(excel.length > 0);
        try (var workbook = new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(excel))) {
            var sheet = workbook.getSheetAt(0);
            var header = sheet.getRow(4);
            assertEquals("Repartición", header.getCell(0).getStringCellValue());
            assertEquals("Categoría cargo", header.getCell(2).getStringCellValue());
            assertEquals("Apellido y nombre de la vacante", header.getCell(7).getStringCellValue());
            assertEquals("Categoría vacante", header.getCell(8).getStringCellValue());
            assertEquals("Categoría solicitada", header.getCell(9).getStringCellValue());
            assertEquals("Ganador", header.getCell(10).getStringCellValue());
            assertEquals("CUIL", header.getCell(11).getStringCellValue());

            var data = sheet.getRow(5);
            assertEquals("HOSPITAL CENTRAL", data.getCell(0).getStringCellValue());
            assertEquals("ENF", data.getCell(1).getStringCellValue());
            assertEquals("ENFERMERO", data.getCell(2).getStringCellValue());
            assertEquals("RES-2026-45", data.getCell(3).getStringCellValue());
            assertEquals("ACTA-12", data.getCell(4).getStringCellValue());
            assertEquals("15/03/2026", data.getCell(5).getStringCellValue());
            assertEquals("45-2026-1", data.getCell(6).getStringCellValue());
            assertEquals("VACANTE De PEREZ JUAN", data.getCell(7).getStringCellValue());
            assertEquals("ENFERMERO", data.getCell(8).getStringCellValue());
            assertEquals("LICENCIADO", data.getCell(9).getStringCellValue());
            assertEquals("PEREZ JUAN", data.getCell(10).getStringCellValue());
            assertEquals("20123456789", data.getCell(11).getStringCellValue());
        }
    }

    @Test
    void rejectsCalledReportWithoutConcursoPermission() {
        CurrentUser user = new CurrentUser(2L, "mmonge@sisge.com", Set.of(),
                Map.of(1L, Set.of("REEMPLAZANTES_VER")), false);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));

        ApiException exception = assertThrows(ApiException.class,
                () -> new ConcursoService(repository, parser, importaciones).reporteVacantesConLlamadoPdf(null, null, null, null));

        assertEquals(HttpStatus.FORBIDDEN, exception.status());
    }

    @Test
    void reportsNotFoundConcurso() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        ApiException exception = assertThrows(ApiException.class,
                () -> new ConcursoService(repository, parser, importaciones).obtener(99L));

        assertEquals(HttpStatus.NOT_FOUND, exception.status());
    }

    @Test
    void allowsReadingWhenPermissionComesFromAnOrganization() {
        CurrentUser user = new CurrentUser(2L, "mmonge@sisge.com", Set.of(),
                Map.of(1L, Set.of("CONCURSOS_VER", "CONCURSOS_EDITAR", "CONCURSOS_IMPORTAR")), false);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));
        when(repository.findById(7L)).thenReturn(Optional.of(parsed("abc", "PEREZ JUAN")));

        ConcursoDtos.Concurso result = new ConcursoService(repository, parser, importaciones).obtener(7L);

        assertEquals("PEREZ JUAN", result.apellidoYNombre());
    }

    @Test
    void rejectsReadingWithoutConcursoPermission() {
        CurrentUser user = new CurrentUser(2L, "mmonge@sisge.com", Set.of(),
                Map.of(1L, Set.of("REEMPLAZANTES_VER")), false);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));

        ApiException exception = assertThrows(ApiException.class,
                () -> new ConcursoService(repository, parser, importaciones).obtener(7L));

        assertEquals(HttpStatus.FORBIDDEN, exception.status());
    }

    @Test
    void acceptsLegacyXlsUpload() throws Exception {
        when(parser.parse(any())).thenReturn(new ConcursoExcelParser.ParseResult(List.of(), List.of()));

        ConcursoDtos.ResumenImportacion result = new ConcursoService(repository, parser, importaciones).importar(
                new MockMultipartFile("file", "Nominado_R.xls", "application/vnd.ms-excel", new byte[]{1}));

        assertEquals("Nominado_R.xls", result.archivoOrigen());
        assertEquals(0, result.totalFilas());
    }

    private static MultipartFile file() {
        return new MockMultipartFile("file", "Nominado_R.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", new byte[]{1});
    }

    private static Concurso parsed(String key, String name) {
        Concurso concurso = new Concurso();
        concurso.setClaveUnica(key);
        concurso.setReparticionCodigo("R1");
        concurso.setReparticionNombre("HOSPITAL CENTRAL");
        concurso.setNum("1");
        concurso.setCod("CARGO A");
        concurso.setEscalafon("ENF");
        concurso.setCodCategoria("A1");
        concurso.setCategoria("ENFERMERO");
        concurso.setApellidoYNombre(name);
        return concurso;
    }
}
