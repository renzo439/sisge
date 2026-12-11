package com.sisge.ms.dto.concurso;

import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class ConcursoDtos {
    private ConcursoDtos() {}

    /** Resumen devuelto por la importación idempotente. */
    public record ResumenImportacion(
            String archivoOrigen,
            Instant fecha,
            Instant archivoModificadoEn,
            String archivoModificadoPor,
            int totalFilas,
            int insertados,
            int actualizados,
            int omitidos,
            List<FilaOmitida> errores) {}

    /** Última importación registrada, para mostrarla al abrir el módulo. */
    public record UltimaImportacion(
            Long id,
            String archivoOrigen,
            Instant fecha,
            String usuario,
            Instant archivoModificadoEn,
            String archivoModificadoPor,
            int totalFilas,
            int insertados,
            int actualizados,
            int omitidos) {}

    public record FilaOmitida(int fila, String motivo) {}

    /** Datos manuales que nunca se pisan al reimportar el Excel. */
    public record DatosExtras(
            String categoriaVacante,
            String agrupamiento,
            String unidadOrganizacionOrigen,
            String categoriaSolicitada,
            String ganador,
            String cuilExtra,
            String numeroExpediente,
            String numeroResolucion,
            String numeroActa,
            LocalDate fechaLlamadoConcurso,
            boolean tieneLlamadoConcurso,
            Instant actualizadoEn) {}

    /** Registro completo (datos base del Excel + datos extras). */
    public record Concurso(
            Long id,
            String claveUnica,
            String reparticionCodigo,
            String reparticionNombre,
            String num,
            String cod,
            String escalafon,
            String codCategoria,
            String categoria,
            String apellidoYNombre,
            String nombreLimpio,
            String etiquetaVacante,
            boolean esVacante,
            String dni,
            String cuil,
            LocalDate fecIngreso,
            LocalDate fecEgreso,
            String sitRevista,
            String estado,
            String especialidadAgrupamiento,
            String instLegal,
            String nroInst,
            LocalDate fecInst,
            LocalDate tomaRazon,
            LocalDate modificado,
            String titulo,
            String cupof,
            String ingresoAdmPub,
            String antigTotalFecha,
            String adicPuesto,
            Integer filaOrigen,
            String archivoOrigen,
            Instant importadoEn,
            Instant actualizadoEn,
            DatosExtras datosExtras) {}

    /**
     * Actualización parcial de datos extras. Un campo {@code null} se deja como estaba y una
     * cadena vacía lo limpia.
     */
    public record ExtrasUpdate(
            @Size(max = 255) String categoriaVacante,
            @Size(max = 255) String agrupamiento,
            @Size(max = 255) String unidadOrganizacionOrigen,
            @Size(max = 255) String categoriaSolicitada,
            @Size(max = 255) String ganador,
            @Size(max = 20) String cuilExtra,
            @Size(max = 100) String numeroExpediente,
            @Size(max = 100) String numeroResolucion,
            @Size(max = 100) String numeroActa,
            /** Fecha en formato ISO {@code yyyy-MM-dd}; cadena vacía la limpia. */
            @Size(max = 10) String fechaLlamadoConcurso,
            Boolean tieneLlamadoConcurso) {}
}
