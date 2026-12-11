package com.sisge.ms.entity;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * Registro histórico de cada importación del Excel de concursos.
 *
 * <p>Guarda quién ejecutó la importación en SISGE y los metadatos de la última actualización
 * del archivo Excel para poder mostrarlos al volver a ingresar al módulo.</p>
 */
@Entity
@Table(name = "concursos_importaciones",
        indexes = @Index(name = "idx_concursos_importaciones_fecha", columnList = "fecha_importacion"))
public class ConcursoImportacion {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;

    @Column(name = "archivo_origen", nullable = false, length = 255) private String archivoOrigen;
    @Column(name = "fecha_importacion", nullable = false) private Instant fechaImportacion;
    @Column(name = "usuario_id", nullable = false) private Long usuarioId;
    @Column(name = "usuario_nombre", nullable = false, length = 255) private String usuarioNombre;

    @Column(name = "archivo_modificado_en") private Instant archivoModificadoEn;
    @Column(name = "archivo_modificado_por", length = 255) private String archivoModificadoPor;

    @Column(name = "total_filas", nullable = false) private int totalFilas;
    @Column(nullable = false) private int insertados;
    @Column(nullable = false) private int actualizados;
    @Column(nullable = false) private int omitidos;

    public Long getId() { return id; }
    public String getArchivoOrigen() { return archivoOrigen; }
    public void setArchivoOrigen(String archivoOrigen) { this.archivoOrigen = archivoOrigen; }
    public Instant getFechaImportacion() { return fechaImportacion; }
    public void setFechaImportacion(Instant fechaImportacion) { this.fechaImportacion = fechaImportacion; }
    public Long getUsuarioId() { return usuarioId; }
    public void setUsuarioId(Long usuarioId) { this.usuarioId = usuarioId; }
    public String getUsuarioNombre() { return usuarioNombre; }
    public void setUsuarioNombre(String usuarioNombre) { this.usuarioNombre = usuarioNombre; }
    public Instant getArchivoModificadoEn() { return archivoModificadoEn; }
    public void setArchivoModificadoEn(Instant archivoModificadoEn) { this.archivoModificadoEn = archivoModificadoEn; }
    public String getArchivoModificadoPor() { return archivoModificadoPor; }
    public void setArchivoModificadoPor(String archivoModificadoPor) { this.archivoModificadoPor = archivoModificadoPor; }
    public int getTotalFilas() { return totalFilas; }
    public void setTotalFilas(int totalFilas) { this.totalFilas = totalFilas; }
    public int getInsertados() { return insertados; }
    public void setInsertados(int insertados) { this.insertados = insertados; }
    public int getActualizados() { return actualizados; }
    public void setActualizados(int actualizados) { this.actualizados = actualizados; }
    public int getOmitidos() { return omitidos; }
    public void setOmitidos(int omitidos) { this.omitidos = omitidos; }
}
