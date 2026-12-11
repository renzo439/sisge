USE sisge;

CREATE TABLE IF NOT EXISTS concursos_importaciones(
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  archivo_origen VARCHAR(255) NOT NULL,
  fecha_importacion TIMESTAMP NOT NULL,
  usuario_id BIGINT NOT NULL,
  usuario_nombre VARCHAR(255) NOT NULL,
  archivo_modificado_en TIMESTAMP NULL,
  archivo_modificado_por VARCHAR(255) NULL,
  total_filas INT NOT NULL,
  insertados INT NOT NULL,
  actualizados INT NOT NULL,
  omitidos INT NOT NULL,
  INDEX idx_concursos_importaciones_fecha(fecha_importacion)
) ENGINE=InnoDB;
