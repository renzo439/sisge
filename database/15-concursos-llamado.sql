USE sisge;

-- Datos extras del llamado a concurso (se editan manualmente y no se pisan al reimportar el Excel).

SET @add_numero_resolucion = (
  SELECT IF(
    COUNT(*) = 0,
    'ALTER TABLE concursos ADD COLUMN numero_resolucion VARCHAR(100) NULL',
    'SELECT 1'
  )
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'concursos'
    AND column_name = 'numero_resolucion'
);
PREPARE stmt FROM @add_numero_resolucion;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @add_numero_acta = (
  SELECT IF(
    COUNT(*) = 0,
    'ALTER TABLE concursos ADD COLUMN numero_acta VARCHAR(100) NULL',
    'SELECT 1'
  )
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'concursos'
    AND column_name = 'numero_acta'
);
PREPARE stmt FROM @add_numero_acta;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @add_fecha_llamado = (
  SELECT IF(
    COUNT(*) = 0,
    'ALTER TABLE concursos ADD COLUMN fecha_llamado_concurso DATE NULL',
    'SELECT 1'
  )
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'concursos'
    AND column_name = 'fecha_llamado_concurso'
);
PREPARE stmt FROM @add_fecha_llamado;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @add_tiene_llamado = (
  SELECT IF(
    COUNT(*) = 0,
    'ALTER TABLE concursos ADD COLUMN tiene_llamado_concurso BOOLEAN NOT NULL DEFAULT FALSE',
    'SELECT 1'
  )
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'concursos'
    AND column_name = 'tiene_llamado_concurso'
);
PREPARE stmt FROM @add_tiene_llamado;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
