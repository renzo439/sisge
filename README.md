# SISGE

API REST para importar reemplazantes desde archivos Excel, revisarlos y consolidarlos en un histÃ³rico. EstÃ¡ desarrollada con Java 17, Spring Boot, Maven y MySQL.

## Requisitos

- JDK 17.
- Docker Desktop, para la opciÃ³n con contenedores, o MySQL 8.0+ instalado localmente.
- Acceso a Maven Central para descargar dependencias en la primera ejecuciÃ³n.

El proyecto usa Maven Wrapper, por lo que no es necesario instalar Maven globalmente. El Wrapper usa Maven 3.9.14 para ser compatible con IntelliJ IDEA.

## EjecuciÃ³n rÃ¡pida con Docker

1. Cree el archivo de variables de entorno:

   ```powershell
   Copy-Item .env.example .env
   ```

2. Edite `.env` y reemplace todos los valores de ejemplo. Genere un secreto JWT de al menos 32 caracteres y use una contraseÃ±a fuerte para el administrador inicial.

   ```dotenv
   MYSQL_USER=sisge
   MYSQL_PASSWORD=una-clave-local-segura
   MYSQL_ROOT_PASSWORD=otra-clave-local-segura
   JWT_SECRET=un-secreto-aleatorio-de-al-menos-32-caracteres
   BOOTSTRAP_ADMIN_EMAIL=admin@example.com
   BOOTSTRAP_ADMIN_PASSWORD=una-clave-de-administrador-segura
   BOOTSTRAP_ADMIN_USERNAME=admin
   ```

3. Inicie la base de datos y la aplicaciÃ³n:

   ```powershell
   docker compose up --build
   ```

La API quedarÃ¡ disponible en `http://localhost:8080`. Docker espera a que MySQL acepte conexiones antes de iniciar la aplicaciÃ³n. MySQL ejecuta automÃ¡ticamente los scripts versionados de `database/` (incluido `04-personal-registry.sql`) solo al crear el volumen `mysql-data` por primera vez. La aplicaciÃ³n usa automÃ¡ticamente `MYSQL_PASSWORD` para conectarse a MySQL, por lo que no debe definir `DB_PASSWORD` cuando usa Docker. Para una instalaciÃ³n limpia, cree un volumen Docker nuevo o ejecute todos los scripts en orden en una base vacÃ­a; no elimine un volumen que contenga datos.

El `Dockerfile` es multi-etapa: compila el proyecto desde el cÃ³digo fuente dentro de la imagen, por lo que no hace falta generar el jar manualmente. DespuÃ©s de actualizar el cÃ³digo, reconstruya la imagen para que los cambios se apliquen:

```powershell
docker compose build --no-cache app
docker compose up -d
```

> No elimine ni reinicialice el volumen de MySQL si contiene datos que desea conservar.
>
> Para actualizar un volumen existente, ejecute cada script nuevo manualmente. Por ejemplo, para aplicar la normalizaciÃ³n del mÃ³dulo de personal:
>
> ```powershell
> Get-Content -Raw database\05-personal-normalization.sql |
>   docker compose exec -T mysql sh -c 'mysql -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" sisge'
> ```

## EjecuciÃ³n local

1. Cree el archivo de variables de entorno si todavÃ­a no existe y reemplace sus valores de ejemplo:

   ```powershell
   Copy-Item .env.example .env
   ```

   La aplicaciÃ³n carga `.env` automÃ¡ticamente al ejecutarse desde la raÃ­z del proyecto. Las variables definidas en PowerShell tienen prioridad sobre este archivo.

2. Cree una base MySQL vacÃ­a y ejecute los scripts en este orden:

   ```powershell
   mysql -u root -p < database\01-schema.sql
   mysql -u root -p sisge < database\02-reference-data.sql
   mysql -u root -p sisge < database\03-add-organizacion-udeo.sql
   mysql -u root -p sisge < database\04-personal-registry.sql
    mysql -u root -p sisge < database\05-personal-normalization.sql
    mysql -u root -p sisge < database\06-organizaciones-gestionar.sql
    mysql -u root -p sisge < database\07-permisos-gestionar.sql
    mysql -u root -p sisge < database\08-historical-hospital-raw.sql
    mysql -u root -p sisge < database\09-historical-dni.sql
    mysql -u root -p sisge < database\10-usuario-username.sql
    mysql -u root -p sisge < database\11-section-view-permissions.sql
    mysql -u root -p sisge < database\12-concursos.sql
    mysql -u root -p sisge < database\13-concursos-estado-amplio.sql
    mysql -u root -p sisge < database\14-concursos-permisos.sql
    mysql -u root -p sisge < database\15-concursos-llamado.sql
    mysql -u root -p sisge < database\16-concursos-importaciones.sql
   ```

3. Para reemplazar algÃºn valor de `.env` solo durante la sesiÃ³n actual de PowerShell, defina las variables de entorno:

   ```powershell
   $env:DB_URL = "jdbc:mysql://localhost:3306/sisge?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
   $env:DB_USERNAME = "sisge"
   $env:DB_PASSWORD = "una-clave-local-segura"
   $env:JWT_SECRET = "un-secreto-aleatorio-de-al-menos-32-caracteres"
   $env:BOOTSTRAP_ADMIN_EMAIL = "admin@example.com"
   $env:BOOTSTRAP_ADMIN_PASSWORD = "una-clave-de-administrador-segura"
   $env:BOOTSTRAP_ADMIN_USERNAME = "admin"
   ```

4. Inicie la aplicaciÃ³n:

   ```powershell
   .\mvnw.cmd spring-boot:run
   ```

   De forma predeterminada queda disponible en `http://localhost:8081`. Para usar otro puerto, asigne `SERVER_PORT` en `.env` con el formato `SERVER_PORT=8082`.

En el primer arranque, el administrador general se crea Ãºnicamente si `BOOTSTRAP_ADMIN_EMAIL` y `BOOTSTRAP_ADMIN_PASSWORD` tienen valores y el correo todavÃ­a no existe. Su nombre de usuario se toma de `BOOTSTRAP_ADMIN_USERNAME` (por defecto `admin`), se normaliza a minÃºsculas y debe ser Ãºnico. Su contraseÃ±a se almacena con BCrypt. Quite `BOOTSTRAP_ADMIN_PASSWORD` de su entorno despuÃ©s de provisionarlo.

## CompilaciÃ³n y pruebas

```powershell
.\mvnw.cmd clean install
```

Si usa IntelliJ IDEA, recargue el proyecto Maven despuÃ©s de abrirlo o cambiar el `pom.xml`: **Maven â†’ Reload All Maven Projects**. El mÃ³dulo compila explÃ­citamente con `release 17`.

## AutenticaciÃ³n

Obtenga un token JWT. El campo `email` acepta tanto el correo como el nombre de usuario (no distingue mayÃºsculas):

```powershell
$body = @{
  email = "admin@example.com"
  password = "una-clave-de-administrador-segura"
} | ConvertTo-Json

Invoke-RestMethod `
  -Method Post `
  -Uri "http://localhost:8080/api/v1/auth/login" `
  -ContentType "application/json" `
  -Body $body
```

Incluya el token recibido en el encabezado `Authorization` con el esquema `Bearer` para los demÃ¡s endpoints.

Para obtener el usuario autenticado y sus permisos:

```powershell
Invoke-RestMethod `
  -Method Get `
  -Uri "http://localhost:8081/api/v1/auth/me" `
  -Headers @{ Authorization = "Bearer $token" }
```

Devuelve `id`, `nombre`, `apellido`, `username`, `email`, `rolGlobal`, `global`, `permissions`, `organizacionId`, `organizacion`, `organizaciones`, `globalPermissions` y `organizationPermissions` (permisos por id de organizaciÃ³n).

`permissions` es la uniÃ³n efectiva de `globalPermissions` y de todos los `organizationPermissions`; es la fuente que debe usar el frontend para mostrar u ocultar mÃ³dulos. `organizacionId` y `organizacion` (`{ id, nombre, udeo }`) son la organizaciÃ³n de trabajo del usuario, elegida como la membresÃ­a activa mÃ¡s antigua; para usuarios globales ambos son `null`. El mismo `organizacionId` se incluye como claim en el JWT firmado, pero el frontend debe leerlo desde `/auth/me`, no decodificar el token. `organizaciones` es la lista completa para la cabecera: para un usuario comÃºn incluye solo las organizaciones donde tiene membresÃ­a activa; para un usuario global incluye **todas** las organizaciones del sistema. EstÃ¡ ordenada por nombre y **no debe usarse para inferir permisos**. Para permisos por organizaciÃ³n usar `organizationPermissions[id]`; para permisos globales, `globalPermissions`. El frontend debe refrescar `/auth/me` en login, recarga y cada cambio de usuario/roles/membresÃ­as.

La autorizaciÃ³n se aplica siempre en el backend y se recarga desde la base en cada request, no desde el claim del JWT: un usuario con solo `REEMPLAZANTES_VER` recibe `403` en endpoints de organizaciÃ³n, roles, permisos, administraciÃ³n, personal, importaciones, etc. En `/api/v1/reemplazantes` solo puede consultar el histÃ³rico y el PDF; si no es global debe enviar `organizacionId` y este debe estar entre sus organizaciones con `REEMPLAZANTES_VER`. El `organizacionId` del token es solo el Ã¡mbito inicial para el front; el backend sigue validando membresÃ­a/permisos. Ocultar botones en el front es solo UX, no seguridad.

Los permisos de acceso por secciÃ³n son `REEMPLAZANTES_VER`, `DASHBOARD_VER`, `LEGAJOS_VER` y `AUDITORIA_VER`. Un `*_VER` habilita la secciÃ³n; las acciones dentro de cada mÃ³dulo requieren permisos adicionales propios (por ejemplo `REEMPLAZANTES_IMPORTAR` o los `IMPORTACIONES_*`). EstÃ¡n cargados en `database/02-reference-data.sql` para instalaciones nuevas y en `database/11-section-view-permissions.sql` para bases existentes; `ADMIN_GENERAL` los recibe todos.

## Dashboard de reemplazos

`GET /api/v1/dashboard/reemplazos` requiere `DASHBOARD_VER`.

ParÃ¡metros:

- `organizacionId`: opcional para global, requerido para no global.
- `desde`, `hasta`: opcionales, formato `YYYY-MM-DD`, filtran por `fecha_cierre`.

Respuesta:

```json
{
  "organizacionId": 10,
  "total": 120,
  "porAnio": [{ "label": "2026", "total": 120 }],
  "porHospital": [{ "label": "Hospital (6118)", "total": 120 }],
  "porFuncion": [{ "label": "EnfermerÃ­a", "total": 80 }],
  "porTipoLicencia": [{ "label": "MÃ©dica", "total": 70 }],
  "porFechaCarga": [{ "label": "2026-11-16", "total": 120 }]
}
```

## DocumentaciÃ³n de la API (Swagger)

La API se documenta automÃ¡ticamente con springdoc-openapi. Con la aplicaciÃ³n en ejecuciÃ³n:

- Swagger UI: `http://localhost:8081/swagger-ui.html`
- OpenAPI JSON: `http://localhost:8081/v3/api-docs`
- OpenAPI YAML: `http://localhost:8081/v3/api-docs.yaml`

Para probar endpoints protegidos, obtenga el token JWT y use el botÃ³n **Authorize** de Swagger UI (esquema `bearerAuth`).

## GestiÃ³n de roles y organizaciones

La administraciÃ³n central gestiona los roles con el permiso global `ROLES_GESTIONAR`:

```text
GET    /api/v1/roles
GET    /api/v1/roles/{id}
POST   /api/v1/roles
PUT    /api/v1/roles/{id}
DELETE /api/v1/roles/{id}
```

Las operaciones de alta y modificaciÃ³n reciben `nombre`, `descripcion`, `globalRole` y la lista de `permisos` por cÃ³digo. Un rol asignado a usuarios, ya sea como rol de organizaciÃ³n o rol global, no puede eliminarse.

Las organizaciones se gestionan con el permiso global `ORGANIZACIONES_GESTIONAR`:

```text
GET    /api/v1/admin/organizaciones
GET    /api/v1/admin/organizaciones/{id}
POST   /api/v1/admin/organizaciones
PUT    /api/v1/admin/organizaciones/{id}
DELETE /api/v1/admin/organizaciones/{id}
```

Las operaciones de alta y modificaciÃ³n reciben `nombre`, `udeo` (Ãºnico) y `descripcion`. Una organizaciÃ³n con usuarios asignados, importaciones, designaciones u otros datos asociados no puede eliminarse.

## GestiÃ³n de permisos

Los permisos se administran con el permiso global `PERMISOS_GESTIONAR` (la consulta tambiÃ©n admite `ROLES_GESTIONAR`, para cargar el catÃ¡logo desde la ediciÃ³n de roles):

```text
GET    /api/v1/permisos
GET    /api/v1/permisos/{id}
POST   /api/v1/permisos
PUT    /api/v1/permisos/{id}
DELETE /api/v1/permisos/{id}
```

Las operaciones de alta y modificaciÃ³n reciben `codigo` y `descripcion`; el cÃ³digo se normaliza a mayÃºsculas, debe ser Ãºnico y solo admite letras, dÃ­gitos y guiones bajos. Un permiso asignado a roles no puede eliminarse. Cambiar el cÃ³digo de un permiso que el sistema evalÃºa (por ejemplo `ROLES_GESTIONAR`) altera la autorizaciÃ³n, porque los servicios lo referencian por cÃ³digo.

## GestiÃ³n de usuarios

Los usuarios de una organizaciÃ³n se consultan y su rol se edita con el permiso `USUARIOS_GESTIONAR` sobre esa organizaciÃ³n:

```text
GET  /api/v1/organizaciones/{organizacionId}/usuarios
GET  /api/v1/organizaciones/{organizacionId}/usuarios/{usuarioId}
POST /api/v1/organizaciones/{organizacionId}/usuarios
PUT  /api/v1/organizaciones/{organizacionId}/usuarios/{usuarioId}/rol
```

El listado y el detalle devuelven `usuarioId`, `nombre`, `apellido`, `username`, `email`, `estado`, `rol` y `createdAt` de la membresÃ­a. El cambio de rol recibe `{ "rol": "OPERADOR" }`.

El alta recibe:

```json
{
  "nombre": "Ana",
  "apellido": "PÃ©rez",
  "username": "ana.perez",
  "email": "ana@example.com",
  "password": "ClaveSegura123!",
  "rol": "OPERADOR"
}
```

`username` es obligatorio, Ãºnico, se normaliza a minÃºsculas y admite letras, dÃ­gitos, puntos, guiones y guiones bajos. `password` es opcional: si se omite o estÃ¡ vacÃ­o se genera una contraseÃ±a temporal de 16 caracteres; si se envÃ­a debe tener entre 8 y 100 caracteres. En ambos casos se almacena con BCrypt y la contraseÃ±a efectiva se devuelve en el campo `password` de la respuesta (201). Ejemplo de la respuesta:

```json
{
  "id": 12,
  "nombre": "Ana",
  "apellido": "PÃ©rez",
  "username": "ana.perez",
  "email": "ana@example.com",
  "organizacionId": 2,
  "organizacionNombre": "Hospital Norte",
  "rol": "OPERADOR",
  "password": "ClaveSegura123!"
}
```

Los usuarios se consultan globalmente y su rol global se edita desde la administraciÃ³n central, con el permiso global `USUARIOS_GESTIONAR`:

```text
```text
GET /api/v1/admin/usuarios?q={texto}
GET /api/v1/admin/usuarios/membresias?q={texto}
GET /api/v1/admin/usuarios/{usuarioId}
PUT /api/v1/admin/usuarios/{usuarioId}/rol-global
PUT /api/v1/admin/usuarios/{usuarioId}/password
```

El listado global acepta `q` para buscar por nombre, apellido, username o email e incluye el `rolGlobal` de cada usuario (o `null`). El rol global se asigna con `{ "rol": "ADMIN_GENERAL" }` o se quita con `rol` nulo o vacio.

Para resetear/blanquear la contrasena de un usuario: `PUT /api/v1/admin/usuarios/{usuarioId}/password` con body `{ "password": "NuevaClave123!" }` para setearla manualmente, o body vacio/`{}`/`password` nulo o vacio para generar una temporal. La contrasena efectiva se devuelve en la respuesta (`id`, `username`, `email`, `password`) y se almacena con BCrypt. Requiere permiso global `USUARIOS_GESTIONAR`.
`GET /api/v1/admin/usuarios/membresias` devuelve la grilla global para administraciÃ³n: una fila por usuario y organizaciÃ³n con `usuarioId`, `nombre`, `apellido`, `username`, `email`, `estado`, `rolGlobal`, `organizacionId`, `organizacionNombre`, `rol`, `membresiaEstado` y `createdAt` (alta en esa organizaciÃ³n). Un usuario sin membresÃ­a (por ejemplo el administrador inicial) aparece con `organizacionId`, `organizacionNombre`, `rol` y `createdAt` en `null`. Acepta el mismo `q` y busca ademÃ¡s por organizaciÃ³n y rol. Requiere el permiso global `USUARIOS_GESTIONAR`.

Un rol global no puede asignarse a una membresÃ­a de organizaciÃ³n y solo un rol global puede usarse como rol global. Los cambios de permisos son efectivos de inmediato: los permisos se evalÃºan contra la base en cada peticiÃ³n, sin depender del token emitido.

## Flujo de importaciÃ³n

1. Un operador sube un `.xlsx` mediante `multipart/form-data`, con la parte `file`, a `POST /api/v1/organizaciones/{organizacionId}/importaciones/upload`.
2. La importaciÃ³n queda en `EN_PROCESO`; sus filas solo existen en la tabla temporal.
3. El operador edita los cinco campos adicionales y envÃ­a la carga a revisiÃ³n.
4. La administraciÃ³n central puede observar, rechazar o aprobar.
5. Aprobar cierra la importaciÃ³n atÃ³micamente y copia las filas a `reemplazantes_historico`.

Para migrar un Excel histÃ³rico que ya fue revisado, un administrador central con los permisos `IMPORTACIONES_APROBAR` e `IMPORTACIONES_CERRAR` puede enviar el archivo mediante `multipart/form-data` a `POST /api/v1/admin/importaciones/organizaciones/{organizacionId}/migrar-historico`. La importaciÃ³n se registra directamente como `CERRADA` y sus filas se copian al histÃ³rico en la misma transacciÃ³n. El archivo debe cumplir el mismo formato y no contener filas con errores.

Para un Excel histÃ³rico consolidado con varios hospitales, use `POST /api/v1/admin/importaciones/migrar-historico-consolidado` con una parte `file` de tipo `multipart/form-data`. El archivo debe incluir las columnas `Hospital` y `UDEO` antes de las columnas habituales. Los valores de `Hospital` y `UDEO` se guardan literalmente tal como vienen en el Excel: no se reemplazan por un id ni se crean organizaciones automÃ¡ticamente. Se genera una importaciÃ³n cerrada por cada combinaciÃ³n de `Hospital` y `UDEO`; la organizaciÃ³n queda nula y puede asociarse mÃ¡s adelante. Para archivos grandes, las filas se insertan en lotes de 500 y la respuesta contiene solo el resumen de cada importaciÃ³n creada. Si alguna fila tiene errores bloqueantes, la respuesta `409` incluye en `details` la fila de Excel (`fila`) y las reglas incumplidas (`errores`), y no se migra ninguna fila.

El histÃ³rico se puede consultar por `organizacionId`, `importacionId`, `reemplazante`, `dni`, `cuil`, `titular`, `lugarTrabajo`, `fechaCarga`, `hospital` o `udeo`. El `dni` se deriva del CUIL al migrar. Las filas migradas sin organizaciÃ³n solo son visibles para usuarios globales con `REEMPLAZANTES_VER` hasta que se les asocie una organizaciÃ³n.

Para imprimir los resultados de una bÃºsqueda, `GET /api/v1/reemplazantes/reporte` acepta **los mismos filtros** que la consulta (salvo `page` y `size`) y devuelve un PDF con las columnas `Reemplazante`, `Desde`, `Hasta` y `Hospital` (con su UDEO entre parÃ©ntesis). El PDF incluye todas las filas que coinciden con los filtros, ordenadas por id, no solo la pÃ¡gina actual; estÃ¡ limitado a 10.000 registros y lo indica en el documento si se alcanza el lÃ­mite. Requiere `REEMPLAZANTES_VER` y aplica las mismas reglas de organizaciÃ³n que la consulta. La respuesta usa `Content-Type: application/pdf` y `Content-Disposition: inline; filename="reporte-reemplazantes-YYYY-MM-DD.pdf"`.

Estados permitidos:

```text
EN_PROCESO -> PENDIENTE_REVISION -> CERRADA
PENDIENTE_REVISION -> OBSERVADA -> PENDIENTE_REVISION
PENDIENTE_REVISION -> RECHAZADA
```

## PadrÃ³n de personal

El padrÃ³n utiliza una carga temporal, seguida de relevamiento, validaciÃ³n central y consolidaciÃ³n. Subir un archivo nunca modifica directamente `personas`, `designaciones` ni `designacion_adicionales`.

### PreparaciÃ³n y carga del Excel

El archivo debe ser `.xlsx`, no estar vacÃ­o y contener datos en la primera hoja. Las cabeceras no distinguen mayÃºsculas, minÃºsculas ni acentos. Son obligatorias `DNI`, `Nombres`, `Apellido` y `Fecha Inicio`; las fechas admiten `yyyy-MM-dd` o `d/M/yyyy`. SisGe conserva todas las columnas y valores originales en `valores_crudos`, incluso las columnas que no reconoce.

El operador autorizado para la organizaciÃ³n carga el archivo:

```text
POST /api/v1/organizaciones/{organizacionId}/personal/importaciones
Content-Type: multipart/form-data
file=<archivo.xlsx>

```

La respuesta contiene el `importacionId`, la cantidad de filas procesadas, vÃ¡lidas y con errores. Consulte el estado y cada fila con:

```text
GET /api/v1/personal/importaciones/{importacionId}
```

### Relevamiento por organizaciÃ³n

El responsable revisa las filas con error y las que requieren confirmaciÃ³n funcional. Para cada correcciÃ³n debe enviar:

```text
PUT /api/v1/personal/importaciones/{importacionId}/filas/{filaId}
```

La revisiÃ³n debe completar los datos personales, la organizaciÃ³n y los IDs de las relaciones aplicables: `dependenciaId`, `sectorId`, `escalafonId`, `categoriaId`, `situacionRevistaId`, `agrupamientoId`, `funcionId`, `tipoAfectacionId` y `tituloId`. Los valores de maestros inexistentes no se crean automÃ¡ticamente: deben darse de alta y luego seleccionarse con su ID correspondiente.

Una persona de una organizaciÃ³n solo puede relevar la importaciÃ³n de esa organizaciÃ³n; no puede cambiar la fila a otra organizaciÃ³n. Cada modificaciÃ³n queda auditada junto con los valores anteriores y nuevos.

### ConfirmaciÃ³n, aprobaciÃ³n y consolidaciÃ³n

Antes de confirmar el Excel, el responsable debe verificar que:

1. Todas las filas estÃ©n marcadas como revisadas.
2. No existan errores de formato, DNI, fechas o campos obligatorios.
3. Las relaciones laborales estÃ©n asociadas a maestros vÃ¡lidos mediante IDs, especialmente escalafÃ³n, categorÃ­a, situaciÃ³n de revista, agrupamiento y funciÃ³n.
4. Los adicionales `ADICIONAL M H` y `ADICIONAL POR JEFATURA` sean numÃ©ricos cuando tengan valor.
5. Las diferencias de DNI y CUIL, posibles duplicados y asignaciones de organizaciÃ³n estÃ©n resueltas.

La administraciÃ³n central ejecuta primero la validaciÃ³n previa, que no modifica las tablas definitivas:

```text
POST /api/v1/admin/personal/importaciones/{importacionId}/validar
```

El resultado informa personas y designaciones nuevas o existentes, maestros faltantes, filas invÃ¡lidas, adicionales invÃ¡lidos y posibles duplicados. Si hay errores bloqueantes, se vuelve al relevamiento.

Cuando la validaciÃ³n es satisfactoria, la administraciÃ³n central aprueba la importaciÃ³n:

```text
POST /api/v1/personal/importaciones/{importacionId}/aprobar
```

La aprobaciÃ³n confirma la carga, pero todavÃ­a no inserta datos definitivos. Finalmente, y solo para una importaciÃ³n aprobada sin errores bloqueantes, la administraciÃ³n inicia la consolidaciÃ³n:

```text
POST /api/v1/admin/personal/importaciones/{importacionId}/consolidar
```

La consolidaciÃ³n crea o actualiza personas por DNI/CUIL, designaciones y adicionales sin duplicar registros vigentes; ademÃ¡s, registra la trazabilidad y la auditorÃ­a. El padrÃ³n consolidado se consulta con:

```text
GET /api/v1/personas?organizacionId={id}&q={texto}
```

Los permisos requeridos son `PERSONAL_IMPORTAR`, `PERSONAL_REVISAR`, `PERSONAL_APROBAR` y `PERSONAL_VER`. La validaciÃ³n, aprobaciÃ³n y consolidaciÃ³n requieren el permiso global `PERSONAL_APROBAR`.

## Concursos / Vacantes

El mÃ³dulo de concursos importa `Nominado_R.xlsx` o `Nominado_R.xls` (formatos Excel `.xlsx` y `.xls`, hoja `Hoja1`, tÃ­tulo en la fila 1 y encabezados en la fila 2) a la tabla `concursos`. Las filas donde `Escalafon` estÃ¡ vacÃ­o y `Num` tiene valor se interpretan como cabeceras de reparticiÃ³n y su cÃ³digo/nombre se propaga a las vacantes siguientes hasta una fila vacÃ­a o una nueva reparticiÃ³n.

La importaciÃ³n es idempotente: cada fila se identifica con una clave estable derivada de la reparticiÃ³n y los datos del cargo. Reimportar el Excel actualiza solo los campos base y conserva los datos extras cargados manualmente (`categoriaVacante`, `agrupamiento`, `unidadOrganizacionOrigen`, `categoriaSolicitada`, `ganador`, `cuilExtra`, `numeroExpediente`, `numeroResolucion`, `numeroActa`, `fechaLlamadoConcurso`, `tieneLlamadoConcurso`).

El resumen de importaciÃ³n incluye `archivoModificadoEn` y `archivoModificadoPor`: la fecha y el Ãºltimo autor guardados por Excel dentro del archivo (`.xlsx`: propiedades principales; `.xls`: informaciÃ³n de resumen). Si el archivo no informa esos datos, ambos campos quedan en `null`.

Cada importación se registra en `concursos_importaciones` con el archivo, la fecha, el usuario de SISGE que la ejecutó y los metadatos del Excel. `GET /api/v1/concursos/importaciones/ultima` devuelve esa Ãºltima carga (requiere `CONCURSOS_IMPORTAR`) y el frontend la muestra al abrir la pestaña Migración.

```text
POST  /api/v1/concursos/importar-excel        multipart/form-data, parte file
GET   /api/v1/concursos/importaciones/ultima  última importación registrada
GET   /api/v1/concursos?reparticion=&escalafon=&apellidoNombre=&q=&page=&size=
GET   /api/v1/concursos/{id}
GET   /api/v1/concursos/reporte/llamados?reparticion=&escalafon=&apellidoNombre=&q=         PDF
GET   /api/v1/concursos/reporte/llamados/excel?reparticion=&escalafon=&apellidoNombre=&q=   Excel (.xlsx)
PATCH /api/v1/concursos/{id}/datos-extras
```

`apellidoNombre` filtra de forma parcial por apellido y nombre (original y limpio). `q` busca de forma parcial por nombre limpio, apellido y nombre original, numero de expediente o estado. El nombre `VACANTE De ...` se normaliza a `nombreLimpio` y se marca con `esVacante`/`etiquetaVacante` para permitir busquedas sin escribir `VACANTE De`. El `PATCH` de datos extras es parcial: un campo omitido o `null` conserva su valor y una cadena vacia lo limpia. La fecha `fechaLlamadoConcurso` usa formato `yyyy-MM-dd` y una cadena vacia la limpia. `GET /api/v1/concursos/reporte/llamados` devuelve un PDF y `GET /api/v1/concursos/reporte/llamados/excel` un archivo `.xlsx` con el mismo criterio: incluye todas las vacantes con `tieneLlamadoConcurso = true` y, además, todas las filas que coincidan con los filtros opcionales `reparticion`, `escalafon`, `apellidoNombre` y `q` (aunque no tengan el tilde). Ambos llevan el encabezado «Subdirección Provincial de Capital Humano» y muestran los filtros aplicados. Columnas: Repartición, Escalafón, Categoría cargo, N° Resolución, N° Acta, Fecha llamado, N° Expediente, Apellido y nombre de la vacante, Categoría vacante, Categoría solicitada, Ganador, CUIL (usa `cuilExtra` y, si está vacío, el CUIL base).

Permisos globales: `CONCURSOS_VER` (listar/ver), `CONCURSOS_IMPORTAR` (importar Excel) y `CONCURSOS_EDITAR` (editar datos extras). Se cargan en `database/14-concursos-permisos.sql` y se asignan a `ADMIN_GENERAL`.

## Estructura del cÃ³digo

El paquete raÃ­z `com.sisge.ms` usa las capas `controller`, `service`, `dto`, `entity`, `repository`, `model`, `mapper`, `security`, `exception` y `config`. Las entidades usan nombres del dominio en espaÃ±ol; los repositorios conservan los nombres en inglÃ©s.

La autorizaciÃ³n se evalÃºa contra el rol de la membresÃ­a del usuario en la organizaciÃ³n objetivo. Los permisos obtenidos en una organizaciÃ³n no dan acceso a datos de otra.
