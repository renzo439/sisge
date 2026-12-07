USE sisge;

INSERT INTO permisos(codigo,descripcion)
SELECT x.codigo,x.descripcion
FROM (
  SELECT 'CONCURSOS_VER' AS codigo,'Ver concursos' AS descripcion
  UNION ALL SELECT 'CONCURSOS_IMPORTAR','Importar Excel de concursos'
  UNION ALL SELECT 'CONCURSOS_EDITAR','Editar datos extras de concursos'
) x
WHERE NOT EXISTS (SELECT 1 FROM permisos p WHERE p.codigo = x.codigo);

INSERT IGNORE INTO rol_permisos(rol_id,permiso_id)
SELECT r.id,p.id
FROM roles r
JOIN permisos p ON p.codigo IN ('CONCURSOS_VER','CONCURSOS_IMPORTAR','CONCURSOS_EDITAR')
WHERE r.nombre = 'ADMIN_GENERAL';
