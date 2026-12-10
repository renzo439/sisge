package com.sisge.ms.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.sisge.ms.dto.concurso.ConcursoDtos;
import com.sisge.ms.entity.Concurso;
import com.sisge.ms.exception.ApiException;
import com.sisge.ms.repository.ConcursoRepository;
import com.sisge.ms.security.CurrentUser;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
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
        when(parser.parse(any())).thenReturn(new ConcursoExcelParser.ParseResult(List.of(parsed), List.of()));
        when(repository.findByClaveUnicaIn(any())).thenReturn(List.of());
        when(repository.save(any(Concurso.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ConcursoDtos.ResumenImportacion result = new ConcursoService(repository, parser).importar(file());

        assertEquals(1, result.totalFilas());
        assertEquals(1, result.insertados());
        assertEquals(0, result.actualizados());
        assertEquals(0, result.omitidos());
        verify(repository).save(parsed);
    }

    @Test
    void updatesBaseFieldsButPreservesManualExtrasOnReimport() throws Exception {
        Concurso existing = parsed("abc", "VACANTE De RAMIREZ ELSA SUSANA");
        existing.setEstado("VACANTE");
        existing.setGanador("RAMIREZ ELSA SUSANA");
        existing.setNumeroExpediente("123-2025-0");
        existing.setCategoriaSolicitada("ENFERMERO");

        Concurso incoming = parsed("abc", "PEREZ JUAN");
        incoming.setEstado("TITULAR");
        incoming.setFecIngreso(LocalDate.of(2025, 1, 10));

        when(parser.parse(any())).thenReturn(new ConcursoExcelParser.ParseResult(List.of(incoming), List.of()));
        when(repository.findByClaveUnicaIn(any())).thenReturn(List.of(existing));

        ConcursoDtos.ResumenImportacion result = new ConcursoService(repository, parser).importar(file());

        assertEquals(0, result.insertados());
        assertEquals(1, result.actualizados());
        assertEquals("TITULAR", existing.getEstado());
        assertEquals("PEREZ JUAN", existing.getApellidoYNombre());
        assertEquals(LocalDate.of(2025, 1, 10), existing.getFecIngreso());
        assertEquals("RAMIREZ ELSA SUSANA", existing.getGanador());
        assertEquals("123-2025-0", existing.getNumeroExpediente());
        assertEquals("ENFERMERO", existing.getCategoriaSolicitada());
        verify(repository, never()).save(any(Concurso.class));
    }

    @Test
    void updatesOnlyManualExtras() {
        Concurso existing = parsed("abc", "PEREZ JUAN");
        when(repository.findById(7L)).thenReturn(Optional.of(existing));
        when(repository.save(any(Concurso.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ConcursoDtos.Concurso result = new ConcursoService(repository, parser).actualizarExtras(7L,
                new ConcursoDtos.ExtrasUpdate("CAT-VAC", "AGR", "ORIGEN", "CAT-SOL", "GANADOR", "20123456789", "45-2026-1"));

        assertEquals("CAT-VAC", result.datosExtras().categoriaVacante());
        assertEquals("AGR", result.datosExtras().agrupamiento());
        assertEquals("ORIGEN", result.datosExtras().unidadOrganizacionOrigen());
        assertEquals("CAT-SOL", result.datosExtras().categoriaSolicitada());
        assertEquals("GANADOR", result.datosExtras().ganador());
        assertEquals("20123456789", result.datosExtras().cuilExtra());
        assertEquals("45-2026-1", result.datosExtras().numeroExpediente());
        assertNotNull(result.datosExtras().actualizadoEn());
        assertEquals("PEREZ JUAN", result.apellidoYNombre());
    }

    @Test
    void reportsNotFoundConcurso() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        ApiException exception = assertThrows(ApiException.class,
                () -> new ConcursoService(repository, parser).obtener(99L));

        assertEquals(HttpStatus.NOT_FOUND, exception.status());
    }

    @Test
    void allowsReadingWhenPermissionComesFromAnOrganization() {
        CurrentUser user = new CurrentUser(2L, "mmonge@sisge.com", Set.of(),
                Map.of(1L, Set.of("CONCURSOS_VER", "CONCURSOS_EDITAR", "CONCURSOS_IMPORTAR")), false);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));
        when(repository.findById(7L)).thenReturn(Optional.of(parsed("abc", "PEREZ JUAN")));

        ConcursoDtos.Concurso result = new ConcursoService(repository, parser).obtener(7L);

        assertEquals("PEREZ JUAN", result.apellidoYNombre());
    }

    @Test
    void rejectsReadingWithoutConcursoPermission() {
        CurrentUser user = new CurrentUser(2L, "mmonge@sisge.com", Set.of(),
                Map.of(1L, Set.of("REEMPLAZANTES_VER")), false);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));

        ApiException exception = assertThrows(ApiException.class,
                () -> new ConcursoService(repository, parser).obtener(7L));

        assertEquals(HttpStatus.FORBIDDEN, exception.status());
    }

    @Test
    void acceptsLegacyXlsUpload() throws Exception {
        when(parser.parse(any())).thenReturn(new ConcursoExcelParser.ParseResult(List.of(), List.of()));

        ConcursoDtos.ResumenImportacion result = new ConcursoService(repository, parser).importar(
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
