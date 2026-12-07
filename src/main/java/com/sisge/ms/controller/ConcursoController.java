package com.sisge.ms.controller;

import com.sisge.ms.dto.concurso.ConcursoDtos;
import com.sisge.ms.service.ConcursoService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/concursos")
public class ConcursoController {
    private final ConcursoService service;

    public ConcursoController(ConcursoService service) {
        this.service = service;
    }

    @PostMapping(value = "/importar-excel", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ConcursoDtos.ResumenImportacion importar(@RequestParam("file") MultipartFile file) {
        return service.importar(file);
    }

    @GetMapping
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
    public ConcursoDtos.Concurso obtener(@PathVariable Long id) {
        return service.obtener(id);
    }

    @PatchMapping("/{id}/datos-extras")
    public ConcursoDtos.Concurso actualizarExtras(@PathVariable Long id, @Valid @RequestBody ConcursoDtos.ExtrasUpdate update) {
        return service.actualizarExtras(id, update);
    }
}
