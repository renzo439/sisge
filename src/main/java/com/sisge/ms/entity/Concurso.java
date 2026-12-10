package com.sisge.ms.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Cargo/vacante proveniente del Excel de concursos (Nominado_R.xlsx).
 *
 * <p>La clave {@code claveUnica} se calcula de forma estable a partir de la repartición y de los
 * datos identificatorios del cargo, de modo que reimportar el Excel actualiza estos campos sin
 * duplicar filas.</p>
 *
 * <p>Los datos extras cargados manualmente ({@code categoriaVacante} a {@code tieneLlamadoConcurso})
 * viven en la misma tabla pero se actualizan únicamente desde el endpoint de datos extras. La
 * reimportación solo aplica {@link #aplicarBaseDesde(Concurso)}, por lo que nunca los pisa.</p>
 */
@Entity
@Table(name = "concursos", uniqueConstraints = @UniqueConstraint(name = "uk_concursos_clave", columnNames = "clave_unica"),
        indexes = {
                @Index(name = "idx_concursos_reparticion", columnList = "reparticion_codigo, reparticion_nombre"),
                @Index(name = "idx_concursos_nombre", columnList = "nombre_limpio"),
                @Index(name = "idx_concursos_expediente", columnList = "numero_expediente")
        })
public class Concurso {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;

    @Column(name = "clave_unica", nullable = false, length = 64) private String claveUnica;

    @Column(name = "reparticion_codigo", length = 100) private String reparticionCodigo;
    @Column(name = "reparticion_nombre", length = 255) private String reparticionNombre;

    @Column(length = 50) private String num;
    @Column(length = 255) private String cod;
    @Column(length = 255) private String escalafon;
    @Column(name = "cod_categoria", length = 50) private String codCategoria;
    @Column(length = 255) private String categoria;

    @Column(name = "apellido_y_nombre", length = 255) private String apellidoYNombre;
    @Column(name = "nombre_limpio", length = 255) private String nombreLimpio;
    @Column(name = "etiqueta_vacante", length = 50) private String etiquetaVacante;
    @Column(name = "es_vacante", nullable = false) private boolean esVacante;

    @Column(length = 20) private String dni;
    @Column(length = 20) private String cuil;

    @Column(name = "fec_ingreso") private LocalDate fecIngreso;
    @Column(name = "fec_egreso") private LocalDate fecEgreso;
    @Column(name = "sit_revista", length = 255) private String sitRevista;
    @Column(length = 1000) private String estado;
    @Column(name = "especialidad_agrupamiento", length = 255) private String especialidadAgrupamiento;
    @Column(name = "inst_legal", length = 255) private String instLegal;
    @Column(name = "nro_inst", length = 100) private String nroInst;
    @Column(name = "fec_inst") private LocalDate fecInst;
    @Column(name = "toma_razon") private LocalDate tomaRazon;
    @Column(name = "modificado") private LocalDate modificado;
    @Column(length = 255) private String titulo;
    @Column(length = 100) private String cupof;
    @Column(name = "ingreso_adm_pub", length = 100) private String ingresoAdmPub;
    @Column(name = "antig_total_fecha", length = 100) private String antigTotalFecha;
    @Column(name = "adic_puesto", length = 100) private String adicPuesto;

    @Column(name = "fila_origen") private Integer filaOrigen;
    @Column(name = "archivo_origen", length = 255) private String archivoOrigen;
    @Column(name = "importado_en", nullable = false) private Instant importadoEn;
    @Column(name = "actualizado_en", nullable = false) private Instant actualizadoEn;

    @Column(name = "categoria_vacante", length = 255) private String categoriaVacante;
    @Column(length = 255) private String agrupamiento;
    @Column(name = "unidad_organizacion_origen", length = 255) private String unidadOrganizacionOrigen;
    @Column(name = "categoria_solicitada", length = 255) private String categoriaSolicitada;
    @Column(length = 255) private String ganador;
    @Column(name = "cuil_extra", length = 20) private String cuilExtra;
    @Column(name = "numero_expediente", length = 100) private String numeroExpediente;
    @Column(name = "numero_resolucion", length = 100) private String numeroResolucion;
    @Column(name = "numero_acta", length = 100) private String numeroActa;
    @Column(name = "fecha_llamado_concurso") private LocalDate fechaLlamadoConcurso;
    @Column(name = "tiene_llamado_concurso", nullable = false) private boolean tieneLlamadoConcurso;
    @Column(name = "extras_actualizado_en") private Instant extrasActualizadoEn;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (importadoEn == null) importadoEn = now;
        actualizadoEn = now;
    }

    @PreUpdate
    void onUpdate() {
        actualizadoEn = Instant.now();
    }

    /**
     * Copia únicamente los campos base del Excel. No toca ninguno de los datos extras manuales.
     */
    public void aplicarBaseDesde(Concurso origen) {
        this.claveUnica = origen.claveUnica;
        this.reparticionCodigo = origen.reparticionCodigo;
        this.reparticionNombre = origen.reparticionNombre;
        this.num = origen.num;
        this.cod = origen.cod;
        this.escalafon = origen.escalafon;
        this.codCategoria = origen.codCategoria;
        this.categoria = origen.categoria;
        this.apellidoYNombre = origen.apellidoYNombre;
        this.nombreLimpio = origen.nombreLimpio;
        this.etiquetaVacante = origen.etiquetaVacante;
        this.esVacante = origen.esVacante;
        this.dni = origen.dni;
        this.cuil = origen.cuil;
        this.fecIngreso = origen.fecIngreso;
        this.fecEgreso = origen.fecEgreso;
        this.sitRevista = origen.sitRevista;
        this.estado = origen.estado;
        this.especialidadAgrupamiento = origen.especialidadAgrupamiento;
        this.instLegal = origen.instLegal;
        this.nroInst = origen.nroInst;
        this.fecInst = origen.fecInst;
        this.tomaRazon = origen.tomaRazon;
        this.modificado = origen.modificado;
        this.titulo = origen.titulo;
        this.cupof = origen.cupof;
        this.ingresoAdmPub = origen.ingresoAdmPub;
        this.antigTotalFecha = origen.antigTotalFecha;
        this.adicPuesto = origen.adicPuesto;
        this.filaOrigen = origen.filaOrigen;
        this.archivoOrigen = origen.archivoOrigen;
    }

    public Long getId() { return id; }
    public String getClaveUnica() { return claveUnica; }
    public void setClaveUnica(String claveUnica) { this.claveUnica = claveUnica; }
    public String getReparticionCodigo() { return reparticionCodigo; }
    public void setReparticionCodigo(String reparticionCodigo) { this.reparticionCodigo = reparticionCodigo; }
    public String getReparticionNombre() { return reparticionNombre; }
    public void setReparticionNombre(String reparticionNombre) { this.reparticionNombre = reparticionNombre; }
    public String getNum() { return num; }
    public void setNum(String num) { this.num = num; }
    public String getCod() { return cod; }
    public void setCod(String cod) { this.cod = cod; }
    public String getEscalafon() { return escalafon; }
    public void setEscalafon(String escalafon) { this.escalafon = escalafon; }
    public String getCodCategoria() { return codCategoria; }
    public void setCodCategoria(String codCategoria) { this.codCategoria = codCategoria; }
    public String getCategoria() { return categoria; }
    public void setCategoria(String categoria) { this.categoria = categoria; }
    public String getApellidoYNombre() { return apellidoYNombre; }
    public void setApellidoYNombre(String apellidoYNombre) { this.apellidoYNombre = apellidoYNombre; }
    public String getNombreLimpio() { return nombreLimpio; }
    public void setNombreLimpio(String nombreLimpio) { this.nombreLimpio = nombreLimpio; }
    public String getEtiquetaVacante() { return etiquetaVacante; }
    public void setEtiquetaVacante(String etiquetaVacante) { this.etiquetaVacante = etiquetaVacante; }
    public boolean isEsVacante() { return esVacante; }
    public void setEsVacante(boolean esVacante) { this.esVacante = esVacante; }
    public String getDni() { return dni; }
    public void setDni(String dni) { this.dni = dni; }
    public String getCuil() { return cuil; }
    public void setCuil(String cuil) { this.cuil = cuil; }
    public LocalDate getFecIngreso() { return fecIngreso; }
    public void setFecIngreso(LocalDate fecIngreso) { this.fecIngreso = fecIngreso; }
    public LocalDate getFecEgreso() { return fecEgreso; }
    public void setFecEgreso(LocalDate fecEgreso) { this.fecEgreso = fecEgreso; }
    public String getSitRevista() { return sitRevista; }
    public void setSitRevista(String sitRevista) { this.sitRevista = sitRevista; }
    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }
    public String getEspecialidadAgrupamiento() { return especialidadAgrupamiento; }
    public void setEspecialidadAgrupamiento(String especialidadAgrupamiento) { this.especialidadAgrupamiento = especialidadAgrupamiento; }
    public String getInstLegal() { return instLegal; }
    public void setInstLegal(String instLegal) { this.instLegal = instLegal; }
    public String getNroInst() { return nroInst; }
    public void setNroInst(String nroInst) { this.nroInst = nroInst; }
    public LocalDate getFecInst() { return fecInst; }
    public void setFecInst(LocalDate fecInst) { this.fecInst = fecInst; }
    public LocalDate getTomaRazon() { return tomaRazon; }
    public void setTomaRazon(LocalDate tomaRazon) { this.tomaRazon = tomaRazon; }
    public LocalDate getModificado() { return modificado; }
    public void setModificado(LocalDate modificado) { this.modificado = modificado; }
    public String getTitulo() { return titulo; }
    public void setTitulo(String titulo) { this.titulo = titulo; }
    public String getCupof() { return cupof; }
    public void setCupof(String cupof) { this.cupof = cupof; }
    public String getIngresoAdmPub() { return ingresoAdmPub; }
    public void setIngresoAdmPub(String ingresoAdmPub) { this.ingresoAdmPub = ingresoAdmPub; }
    public String getAntigTotalFecha() { return antigTotalFecha; }
    public void setAntigTotalFecha(String antigTotalFecha) { this.antigTotalFecha = antigTotalFecha; }
    public String getAdicPuesto() { return adicPuesto; }
    public void setAdicPuesto(String adicPuesto) { this.adicPuesto = adicPuesto; }
    public Integer getFilaOrigen() { return filaOrigen; }
    public void setFilaOrigen(Integer filaOrigen) { this.filaOrigen = filaOrigen; }
    public String getArchivoOrigen() { return archivoOrigen; }
    public void setArchivoOrigen(String archivoOrigen) { this.archivoOrigen = archivoOrigen; }
    public Instant getImportadoEn() { return importadoEn; }
    public void setImportadoEn(Instant importadoEn) { this.importadoEn = importadoEn; }
    public Instant getActualizadoEn() { return actualizadoEn; }
    public String getCategoriaVacante() { return categoriaVacante; }
    public void setCategoriaVacante(String categoriaVacante) { this.categoriaVacante = categoriaVacante; }
    public String getAgrupamiento() { return agrupamiento; }
    public void setAgrupamiento(String agrupamiento) { this.agrupamiento = agrupamiento; }
    public String getUnidadOrganizacionOrigen() { return unidadOrganizacionOrigen; }
    public void setUnidadOrganizacionOrigen(String unidadOrganizacionOrigen) { this.unidadOrganizacionOrigen = unidadOrganizacionOrigen; }
    public String getCategoriaSolicitada() { return categoriaSolicitada; }
    public void setCategoriaSolicitada(String categoriaSolicitada) { this.categoriaSolicitada = categoriaSolicitada; }
    public String getGanador() { return ganador; }
    public void setGanador(String ganador) { this.ganador = ganador; }
    public String getCuilExtra() { return cuilExtra; }
    public void setCuilExtra(String cuilExtra) { this.cuilExtra = cuilExtra; }
    public String getNumeroExpediente() { return numeroExpediente; }
    public void setNumeroExpediente(String numeroExpediente) { this.numeroExpediente = numeroExpediente; }
    public String getNumeroResolucion() { return numeroResolucion; }
    public void setNumeroResolucion(String numeroResolucion) { this.numeroResolucion = numeroResolucion; }
    public String getNumeroActa() { return numeroActa; }
    public void setNumeroActa(String numeroActa) { this.numeroActa = numeroActa; }
    public LocalDate getFechaLlamadoConcurso() { return fechaLlamadoConcurso; }
    public void setFechaLlamadoConcurso(LocalDate fechaLlamadoConcurso) { this.fechaLlamadoConcurso = fechaLlamadoConcurso; }
    public boolean isTieneLlamadoConcurso() { return tieneLlamadoConcurso; }
    public void setTieneLlamadoConcurso(boolean tieneLlamadoConcurso) { this.tieneLlamadoConcurso = tieneLlamadoConcurso; }
    public Instant getExtrasActualizadoEn() { return extrasActualizadoEn; }
    public void setExtrasActualizadoEn(Instant extrasActualizadoEn) { this.extrasActualizadoEn = extrasActualizadoEn; }
}
