package com.sisge.ms.service;

import com.sisge.ms.dto.concurso.ConcursoDtos;
import com.sisge.ms.entity.Concurso;
import com.sisge.ms.exception.ApiException;
import com.sisge.ms.repository.ConcursoRepository;
import com.sisge.ms.security.CurrentUser;
import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ConcursoService {
    private final ConcursoRepository concursos;
    private final ConcursoExcelParser parser;

    public ConcursoService(ConcursoRepository concursos, ConcursoExcelParser parser) {
        this.concursos = concursos;
        this.parser = parser;
    }

    /**
     * Importa el Excel de forma idempotente: por cada clave estable inserta o actualiza los campos
     * base del Excel. Los datos extras manuales no se tocan.
     */
    @Transactional
    public ConcursoDtos.ResumenImportacion importar(MultipartFile file) {
        CurrentUser.get().requirePermission("CONCURSOS_IMPORTAR");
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
        return new ConcursoDtos.ResumenImportacion(
                file.getOriginalFilename(), now,
                filas.size() + omitidas.size(),
                insertados, actualizados, omitidas.size(), omitidas);
    }

    @Transactional(readOnly = true)
    public Page<ConcursoDtos.Concurso> listar(String reparticion, String escalafon, String apellidoNombre, String q, Pageable pageable) {
        CurrentUser.get().requirePermission("CONCURSOS_VER");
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
        return concursos.findAll(specification, pageable).map(this::toDto);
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
        concurso.setExtrasActualizadoEn(Instant.now());
        return toDto(concursos.save(concurso));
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

    private static String like(String value) {
        return "%" + value.trim().toLowerCase(Locale.ROOT) + "%";
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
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
                        value.getExtrasActualizadoEn()));
    }
}
