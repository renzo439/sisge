USE sisge;

SET @drop_estado_index = (
  SELECT IF(
    COUNT(*) > 0,
    'ALTER TABLE concursos DROP INDEX idx_concursos_estado',
    'SELECT 1'
  )
  FROM information_schema.statistics
  WHERE table_schema = DATABASE()
    AND table_name = 'concursos'
    AND index_name = 'idx_concursos_estado'
);
PREPARE stmt FROM @drop_estado_index;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

ALTER TABLE concursos MODIFY estado VARCHAR(1000) NULL;
