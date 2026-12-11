package com.sisge.ms.controller;

import com.sisge.ms.dto.concurso.ConcursoDtos;
import com.sisge.ms.service.ConcursoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/concursos")
@Tag(name = "Concursos")
public class ConcursoController {
    private final ConcursoService service;

    public ConcursoController(ConcursoService service) {
        this.service = service;
    }

    @PostMapping(value = "/importar-excel", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Importa Excel de concursos (requiere CONCURSOS_IMPORTAR)")
    public ConcursoDtos.ResumenImportacion importar(@RequestParam("file") MultipartFile file) {
        return service.importar(file);
    }

    @GetMapping("/importaciones/ultima")
    @Operation(summary = "Última importación de concursos (requiere CONCURSOS_IMPORTAR)")
    public ConcursoDtos.UltimaImportacion ultimaImportacion() {
        return service.ultimaImportacion().orElse(null);
    }

    @GetMapping
    @Operation(summary = "Lista concursos (requiere CONCURSOS_VER)")
    public Page<ConcursoDtos.Concurso> listar(
            @RequestParam(required = false) String reparticion,
            @RequestParam(required = false) String escalafon,
            @RequestParam(name = "apellidoNombre", required = false) String apellidoNombre,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 100),
                Sort.by("id").ascending());
        return service.listar(reparticion, escalafon, apellidoNombre, q, pageable);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Obtiene un concurso (requiere CONCURSOS_VER)")
    public ConcursoDtos.Concurso obtener(@PathVariable Long id) {
        return service.obtener(id);
    }

    @GetMapping(value = "/reporte/llamados", produces = MediaType.APPLICATION_PDF_VALUE)
    @Operation(summary = "Reporte PDF de vacantes con llamado a concurso y filas filtradas (requiere CONCURSOS_VER)")
    public ResponseEntity<byte[]> reporteLlamadosPdf(
            @RequestParam(required = false) String reparticion,
            @RequestParam(required = false) String escalafon,
            @RequestParam(name = "apellidoNombre", required = false) String apellidoNombre,
            @RequestParam(required = false) String q) {
        byte[] pdf = service.reporteVacantesConLlamadoPdf(reparticion, escalafon, apellidoNombre, q);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "inline; filename=\"reporte-vacantes-llamado-concurso-" + LocalDate.now() + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .contentLength(pdf.length)
                .body(pdf);
    }

    @GetMapping(value = "/reporte/llamados/excel", produces = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    @Operation(summary = "Reporte Excel de vacantes con llamado a concurso y filas filtradas (requiere CONCURSOS_VER)")
    public ResponseEntity<byte[]> reporteLlamadosExcel(
            @RequestParam(required = false) String reparticion,
            @RequestParam(required = false) String escalafon,
            @RequestParam(name = "apellidoNombre", required = false) String apellidoNombre,
            @RequestParam(required = false) String q) {
        byte[] excel = service.reporteVacantesConLlamadoExcel(reparticion, escalafon, apellidoNombre, q);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"reporte-vacantes-llamado-concurso-" + LocalDate.now() + ".xlsx\"")
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .contentLength(excel.length)
                .body(excel);
    }

    @PatchMapping("/{id}/datos-extras")
    @Operation(summary = "Actualiza datos extras (requiere CONCURSOS_EDITAR)")
    public ConcursoDtos.Concurso actualizarExtras(@PathVariable Long id, @Valid @RequestBody ConcursoDtos.ExtrasUpdate update) {
        return service.actualizarExtras(id, update);
    }
}
