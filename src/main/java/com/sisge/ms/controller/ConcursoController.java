package com.sisge.ms.controller;

import com.sisge.ms.dto.concurso.ConcursoDtos;
import com.sisge.ms.service.ConcursoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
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

    @PatchMapping("/{id}/datos-extras")
    @Operation(summary = "Actualiza datos extras (requiere CONCURSOS_EDITAR)")
    public ConcursoDtos.Concurso actualizarExtras(@PathVariable Long id, @Valid @RequestBody ConcursoDtos.ExtrasUpdate update) {
        return service.actualizarExtras(id, update);
    }
}
