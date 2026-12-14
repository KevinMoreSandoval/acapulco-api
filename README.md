
# Acapulco Indications

Despliegue de producción: [Spring Boot en Vercel con Container Runtime](PRODUCTION.md).

Primera publicación: [guía paso a paso de Vercel y Neon para ambos proyectos](GUIA_VERCEL.md).

API REST para consultar análisis de laboratorio, condiciones, indicaciones e
interpretaciones, y administrar tipos de análisis, usuarios y roles.

## Requisitos

- Java JDK 25.
- PostgreSQL iniciado y una base de datos disponible.
- Maven Wrapper incluido en el repositorio; no es necesario instalar Maven por separado.

El proyecto utiliza Spring Boot 4.2.0, Spring Data JPA, Spring Security y springdoc-openapi 3.2.1.

## Despliegue en Vercel

La web y la API se publican como dos proyectos independientes en Vercel:

| Proyecto | Root Directory | Framework |
| --- | --- | --- |
| Backend | `acapulco-indications`, si el repositorio contiene ambas carpetas | Container |
| Frontend | `lab-indications`, si el repositorio contiene ambas carpetas | Next.js |

Si cada proyecto tiene su propio repositorio, usar la raíz de ese repositorio.
`Dockerfile.vercel` compila la API con Maven y Java 25, y ejecuta el JAR en una imagen
JRE con usuario sin privilegios. `vercel.json` selecciona Container y configura
`SPRING_PROFILES_ACTIVE=prod` y `PORT=8080`. No se requieren comandos de build de Node.

El [Container Runtime de Vercel](https://vercel.com/docs/functions/runtimes/container)
permite ejecutar el servidor HTTP de Spring Boot y actualmente está en beta. La base
PostgreSQL debe ser externa y persistente; los datos no deben guardarse en el contenedor.

Registrar las variables en la configuración del proyecto de Vercel usando
[.env.production.example](.env.production.example) como plantilla:

| Variable | Configuración |
| --- | --- |
| `DB_URL` | URL JDBC del PostgreSQL de producción, con TLS según el proveedor. |
| `DB_USERNAME`, `DB_PASSWORD` | Credenciales de esa base. |
| `DB_POOL_MAX_SIZE` | Máximo de conexiones por instancia; por defecto `5`. |
| `MAIL_HOST`, `MAIL_PORT` | Servidor SMTP y puerto STARTTLS; Gmail utiliza `587`. |
| `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM` | Cuenta remitente y contraseña de aplicación de esa misma cuenta. |
| `APP_PUBLIC_URL` | `https://<frontend>.vercel.app`, sin rutas adicionales. |
| `BOOTSTRAP_ADMIN_ENABLED` | `false`; habilitar únicamente para la creación inicial controlada del superadmin. |

En el proyecto del frontend, configurar
`BACKEND_API_URL=https://<backend>.vercel.app/api/v1`. Reemplazar los dominios de ejemplo
por los estables de producción y separar las variables y bases de datos de Preview.

El perfil `prod` mantiene Hibernate en `validate`, desactiva el baseline automático de
Flyway, HTTP Basic, Swagger y las cuentas de laboratorio. El arranque aplica las
migraciones pendientes contra la base configurada. No subir archivos `.env` ni
credenciales: `.gitignore`, `.vercelignore` y `.dockerignore` excluyen los archivos locales.

Consultar [PRODUCTION.md](PRODUCTION.md) para el primer superadmin, la validación del
contenedor, las migraciones y las comprobaciones posteriores al despliegue.

## Inicio rápido

Ejecuta los comandos desde la raíz del proyecto. Si todavía no tienes `.env`, copia la plantilla:

```powershell
Copy-Item .env.example .env
```

Completa las credenciales y la URL de PostgreSQL en `.env`, siguiendo la sección
[Configuración y autenticación](#configuración-y-autenticación). Si ya existe `.env`, edítalo directamente.
La base indicada en `DB_URL` debe existir; para crear la usada en la configuración local actual:

```sql
CREATE DATABASE acapulco_db;
```

Inicia la aplicación:

```powershell
.\mvnw.cmd spring-boot:run
```

Abre [Swagger UI](http://localhost:8080/swagger-ui/index.html).
La base de la API es `http://localhost:8080/api/v1`; por ejemplo,
puedes consultar [los análisis](http://localhost:8080/api/v1/laboratory-analyses) sin iniciar sesión.

El puerto HTTP predeterminado es `8080`. Para cambiarlo en la terminal actual:

```powershell
$env:SERVER_PORT = '8081'
.\mvnw.cmd spring-boot:run
```

En macOS o Linux, utiliza `./mvnw` en lugar de `.\mvnw.cmd`.

`GET /api/v1/auth/me` incluye además `firstName`, `lastName` y `profileImageUrl` del perfil
del usuario autenticado. Devuelve `null` si no hay perfil, sin exigir permisos de gestión
de usuarios. No expone documento, teléfono ni fecha de nacimiento y utiliza `no-store`.

## Migraciones de base de datos

Flyway ejecuta las migraciones SQL de `src/main/resources/db/migration` y la migración
Java de `src/main/java/db/migration` al arrancar, antes de que Hibernate valide el modelo.
Se utilizan las versiones gestionadas
por Spring Boot y el módulo PostgreSQL. Mantén `DB_DDL_AUTO=validate` también en tu `.env`
existente; retira cualquier override `SPRING_JPA_HIBERNATE_DDL_AUTO=update`.

| Versión | Cambio |
| --- | --- |
| V1 | Esquema inicial: catálogo, detalles, usuarios, roles, permisos, estadísticas y auditoría. |
| V2 | Tokens de acceso y su índice de expiración. |
| V3 | Fecha de creación de las pruebas; conserva `NULL` en registros sin fecha histórica. |
| V4 | Categorías principales: nombre y descripción. |
| V5 | Tipos de muestra y relación muchos a muchos con pruebas. |
| V6 | Tipos de muestra iniciales: nombre y descripción. |
| V7 | Códigos de dominio estables para las categorías principales. |
| V8 | Elimina la sección Instrucciones y borra sus datos existentes. |
| V9 | Migración Java: convierte los IDs de pruebas y sus referencias a UUID, conservando relaciones e historial. |
| V10 | Archivado lógico de pruebas mediante `archived_at`. |
| V11 | Invitaciones de un solo uso para crear la contraseña. |

Una base vacía ejecuta V1 a V11 automáticamente. El bootstrap de cuentas y roles
continúa en el servicio de seguridad existente, después de crear el esquema. Esta
integración carga los catálogos iniciales descritos más abajo.

Para adoptar una base existente sin `flyway_schema_history`:

1. Verifica que `DB_URL` apunta a la base prevista y conserva una copia de sus datos.
2. Compara su estructura con `V1__initial_schema.sql`: las tablas y columnas del esquema
   base deben existir. El baseline registra una versión; no verifica ni repara el esquema.
3. Mantén `DB_DDL_AUTO=validate` y activa `FLYWAY_BASELINE_ON_MIGRATE=true` solo en ese primer arranque.
4. Flyway registra el baseline en versión 1 y aplica las migraciones posteriores hasta V11. V2 y V3
   admiten que los antiguos scripts manuales ya se hayan ejecutado, conservando sus datos.
5. Una vez completado el arranque y la validación, vuelve a `FLYWAY_BASELINE_ON_MIGRATE=false`.

El baseline automático está desactivado por defecto: una base con tablas y sin historial
requiere esa adopción explícita. `clean` está deshabilitado. Realiza la adopción por entorno
después de comprobar la estructura de su base. El perfil `prod` desactiva el baseline
automático: una adopción requiere un procedimiento controlado antes de ese arranque.

Para cambios posteriores, agrega `V12__descripcion.sql`, `V13__descripcion.sql`, etc. No
edites migraciones ya aplicadas: Flyway valida sus checksums. No ejecutes de nuevo los
antiguos scripts manuales; su contenido ahora pertenece a V2 y V3.

Las pruebas usan las mismas migraciones sobre H2 en modo PostgreSQL y `ddl-auto=validate`.
`FlywayMigrationTests` comprueba bases vacías, adopción de bases con datos, reinicios y
checksums. También admite una instancia PostgreSQL **desechable** mediante las propiedades
de test `test.flyway.jdbc-url` y `test.flyway.user`: crea y elimina únicamente esquemas
temporales `flyway_test_*`. La instancia de prueba debe permitir conexión sin contraseña.

Referencias: [inicialización de Spring Boot](https://docs.spring.io/spring-boot/how-to/data-initialization.html),
[baseline de Flyway](https://documentation.red-gate.com/flyway/reference/configuration/flyway-namespace/flyway-baseline-on-migrate-setting).

## API REST

### Swagger UI

Con la aplicación iniciada, abre [Swagger UI](http://localhost:8080/swagger-ui/index.html).
La especificación OpenAPI está disponible en [JSON](http://localhost:8080/v3/api-docs).
En desarrollo la documentación es pública y muestra los cuerpos Request y Response de
cada operación. Con `SPRING_PROFILES_ACTIVE=prod`, Swagger y OpenAPI están desactivados.
Para probar operaciones protegidas, ejecuta `POST /api/v1/auth/login` con el email y la
contraseña de un usuario activo. Copia `accessToken` y pégalo en **Authorize → bearerAuth**.
Las consultas públicas no requieren autorización.
Si cambias el puerto HTTP, ajusta estas direcciones.

Para ejecutar una petición, selecciona el endpoint, pulsa **Try it out**, completa los
parámetros o el cuerpo JSON y pulsa **Execute**. Usa **Authorize** antes de probar una operación protegida.

Se utiliza springdoc-openapi `3.2.1`, compatible con Spring Boot `4.2.x` según su
[matriz oficial](https://springdoc.org/#what-is-the-compatibility-matrix-of-springdoc-openapi-with-spring-boot).

Base: `/api/v1`. Los cuerpos de las solicitudes y respuestas usan JSON y campos en camelCase.
Los controladores reciben DTOs validados, delegan las operaciones a servicios transaccionales
y utilizan repositorios JPA. Las entidades no se serializan directamente.

Los DTOs están separados en `dto/request` y `dto/response`, con nombres por recurso
como `AnalysisTypeRequest` y `AnalysisTypeResponse`. Las asignaciones de roles
reciben sus IDs en la ruta y no necesitan un cuerpo Request.

### Configuración y autenticación

La aplicación carga automáticamente el archivo `.env` de la raíz. Completa los valores
de `.env.example` en tu `.env` local:

```properties
DB_URL=jdbc:postgresql://localhost:5432/acapulco_db
DB_USERNAME=postgres
DB_PASSWORD=<contraseña-postgresql>
DB_DDL_AUTO=validate
ADMIN_EMAIL=admin@acapulco.local
ADMIN_PASSWORD=<contraseña-inicial-de-al-menos-12-caracteres>
```

El archivo se interpreta como Java Properties: escribe los valores sin comillas y sin
`export`. `.env` y los archivos `.env.*` con credenciales están excluidos de Git;
`.env.example` contiene solo valores de ejemplo. Usa `DB_DDL_AUTO=validate` tanto en desarrollo como en producción; Flyway crea y actualiza el esquema.

La base `acapulco_db` debe existir y PostgreSQL debe aceptar conexiones en el puerto
configurado. Para crear una base local vacía, conectado como un usuario con permisos:

```sql
CREATE DATABASE acapulco_db;
```

La plantilla utiliza el puerto PostgreSQL estándar `5432`; ajustarlo al servicio que
utilices. El puerto de PostgreSQL es independiente del puerto HTTP `8080` de la API.

| Variable | Uso |
| --- | --- |
| `DB_URL` | URL JDBC con host, puerto y nombre de la base. |
| `DB_USERNAME` | Usuario de PostgreSQL. |
| `DB_PASSWORD` | Contraseña de PostgreSQL. |
| `DB_DDL_AUTO` | Mantener en `validate`: Hibernate comprueba el esquema gestionado por Flyway. |
| `FLYWAY_BASELINE_ON_MIGRATE` | `false` por defecto. Activar solo en la primera adopción de una base existente compatible. |
| `ADMIN_EMAIL` | Email del administrador inicial; por defecto `admin@acapulco.local`. |
| `ADMIN_PASSWORD` | Contraseña inicial, mínimo 12 caracteres; requerida al inicializar una tabla de usuarios vacía. |
| `BOOTSTRAP_LAB_ADMIN_ENABLED` | `false` por defecto. Activar solo para crear una cuenta ADMIN de pruebas locales. |
| `LAB_ADMIN_EMAIL` | Correo de la cuenta inicial de laboratorio (`ADMIN`). Vacío por defecto. |
| `LAB_ADMIN_PASSWORD` | Contraseña inicial del laboratorio: mínimo 12 caracteres y máximo 72 bytes UTF-8. |
| `BOOTSTRAP_ADMIN_ENABLED` | `true` por defecto; activa la inicialización de seguridad y de las cuentas configuradas. |
| `AUTH_TOKEN_LIFETIME` | Duración absoluta del token en formato ISO-8601: `PT30M` por defecto; entre `PT1M` y `PT24H`. |
| `AUTH_BASIC_ENABLED` | `false` por defecto. Compatibilidad temporal con clientes HTTP Basic; mantener desactivada en producción. |

Las credenciales de PostgreSQL y las del administrador de la API son independientes.
Sin `DB_DDL_AUTO`, la configuración principal usa `validate`. Flyway ejecuta las migraciones pendientes antes de inicializar JPA; consulta la sección de migraciones para adoptar una base existente.

También puedes configurar las propiedades estándar mediante variables de entorno,
que tienen prioridad sobre la configuración del archivo:

```powershell
$env:SPRING_DATASOURCE_URL = 'jdbc:postgresql://localhost:5432/acapulco_db'
$env:SPRING_DATASOURCE_USERNAME = '<usuario-postgresql>'
$env:SPRING_DATASOURCE_PASSWORD = '<contraseña-postgresql>'
$env:ADMIN_EMAIL = 'admin@acapulco.local'
$env:ADMIN_PASSWORD = '<contraseña-inicial-de-al-menos-12-caracteres>'
.\mvnw.cmd spring-boot:run
```

La autenticación usa tokens Bearer obtenidos con el email y la contraseña de los registros de `users`.
Solo pueden autenticarse usuarios con `is_active=true`. Las contraseñas se almacenan
mediante PBKDF2 y no aparecen en las respuestas. Usa HTTPS al desplegar la API.

#### Login y cierre de sesión

```http
POST /api/v1/auth/login
Content-Type: application/json

{"email":"admin@acapulco.local","password":"<contraseña>"}
```

La respuesta `200` contiene `accessToken`, `tokenType` (`Bearer`), `expiresAt` (UTC)
y `expiresIn` (segundos). Envía `Authorization: Bearer <accessToken>` para consultar
`GET /api/v1/auth/me` y realizar las operaciones permitidas. Cierra la sesión con
`POST /api/v1/auth/logout` y ese mismo encabezado: devuelve `204` e invalida ese token;
otros dispositivos conservan sus sesiones. Al expirar el token, inicia sesión de nuevo.
No hay renovación automática ni registro público de cuentas.

Los tokens contienen 256 bits aleatorios y la base guarda solo su hash SHA-256. Expiran
a los 30 minutos por defecto. Cada petición comprueba la cuenta activa, la contraseña
actual y los roles y permisos vigentes. Cambiar la contraseña invalida todos los tokens
anteriores; eliminar o desactivar la cuenta impide utilizarlos. Las respuestas no crean
cookies ni sesiones HTTP y usan `Cache-Control: no-store`. En un cliente web, mantén el
token en memoria y elimínalo al salir; evita guardarlo en `localStorage` o incluirlo en URLs.
La API solo acepta el token mediante el encabezado `Authorization`.

El login admite hasta 5 intentos por cuenta y 50 por dirección IP en ventanas de 15 minutos,
incluyendo intentos exitosos. Se cuenta antes de verificar la contraseña para limitar también
peticiones concurrentes. Responde `429` y `Retry-After` al superar el límite. Los límites
son locales al proceso, usan memoria acotada y se reinician con la aplicación. Para varias
réplicas, añade un límite compartido en el gateway o Redis. Se usa la dirección de la conexión,
sin confiar directamente en `X-Forwarded-For`: configura el proxy de confianza al desplegar.
HTTP Basic está desactivado por defecto; habilitarlo omite estos límites de login y permite
seguir autenticándose con contraseña después de un logout, por lo que es solo una opción de
compatibilidad temporal. El CSRF está desactivado porque se autentica mediante encabezados
explícitos y no mediante cookies; no habilites autenticación por cookies sin revisar esa política.

Flyway crea la tabla y el índice mediante `V2__access_tokens.sql`. Los tokens expirados se eliminan
al iniciar sesiones nuevas; para limpieza periódica adicional puede programarse
`DELETE FROM access_tokens WHERE expires_at <= CURRENT_TIMESTAMP`.

Controles de referencia: [autenticación OWASP](https://cheatsheetseries.owasp.org/cheatsheets/Authentication_Cheat_Sheet.html)
y [gestión de sesiones OWASP](https://cheatsheetseries.owasp.org/cheatsheets/Session_Management_Cheat_Sheet.html).

En una base sin usuarios, el primer arranque crea el superadministrador de `ADMIN_EMAIL`,
su contraseña de `ADMIN_PASSWORD` y los roles iniciales indicados abajo. En arranques
posteriores no se sobrescriben usuarios ni contraseñas. La política inicial no se reaplica
después de su creación o conversión desde la versión anterior.
Para pruebas locales, activa `BOOTSTRAP_LAB_ADMIN_ENABLED=true` y configura `LAB_ADMIN_EMAIL`
y `LAB_ADMIN_PASSWORD`. El arranque crea además una cuenta
activa con el rol `ADMIN`, incluso cuando ya existe el superadmin. La contraseña se guarda
con hash y las credenciales nunca se cargan mediante migraciones SQL. Esta cuenta solo
recibe permisos de catálogo; no obtiene acceso de superadministrador.

```properties
BOOTSTRAP_LAB_ADMIN_ENABLED=true
LAB_ADMIN_EMAIL=<correo-del-administrador-de-laboratorio>
LAB_ADMIN_PASSWORD=<contraseña-inicial-de-al-menos-12-caracteres>
```

La creación está desactivada por defecto y debe mantenerse desactivada en producción.
Las credenciales de prueba van únicamente en el `.env` local ignorado por Git.
Si ambos valores están vacíos, no se crea la cuenta de laboratorio. Para una cuenta nueva
se requieren ambos valores válidos. Si la cuenta ya existe con rol `ADMIN`, se conservan
su contraseña, estado, asignaciones y permisos; no se duplican cuentas ni auditorías. Si
el correo pertenece a otra cuenta sin ese rol, el arranque devuelve un error de configuración
y no cambia esa cuenta. Usa correos distintos para superadmin y laboratorio.

`ADMIN_USERNAME` y `SPRING_SECURITY_USER_PASSWORD` ya no configuran una cuenta en memoria.
Cambiar `.env` después del primer arranque no cambia la contraseña guardada: actualízala
mediante la API con un usuario autorizado.

Al arrancar con la política anterior y sin un rol `SUPER_ADMIN`, se convierte el antiguo
`ADMIN` con permisos de administración en `SUPER_ADMIN`, conservando UUID y asignaciones.
`EDITOR` se convierte en el nuevo `ADMIN` de laboratorio. El antiguo `VIEWER`, si no tiene
permisos, se retira con sus asignaciones; las cuentas se conservan y siguen pudiendo consultar
el contenido público. Esta conversión no cambia contraseñas y no vuelve a aplicar permisos
en reinicios posteriores. Usa `BOOTSTRAP_ADMIN_ENABLED=false` para desactivar la inicialización
y la conversión. Si la base existente no corresponde a esa política anterior, configura su
administración mediante una migración explícita.

| Operación | Acceso |
| --- | --- |
| Consultar tipos y pruebas publicadas con sus detalles (`GET`, `HEAD`) | Público. |
| Consultar pruebas en borrador y sus detalles | Permiso `CATALOG_READ_DRAFTS`. |
| Crear, actualizar o eliminar contenido del catálogo | Permiso `CATALOG_CREATE`, `CATALOG_UPDATE` o `CATALOG_DELETE`, respectivamente. |
| Publicar u ocultar pruebas | `CATALOG_PUBLISH`. |
| Gestionar usuarios y perfiles | Rol `SUPER_ADMIN` y permiso `USERS_READ`, `USERS_CREATE`, `USERS_UPDATE` o `USERS_DELETE`, según la operación. |
| Gestionar roles | Rol `SUPER_ADMIN` y permiso `ROLES_READ`, `ROLES_CREATE`, `ROLES_UPDATE` o `ROLES_DELETE`, según la operación. |
| Asignar o retirar roles de usuarios | Rol `SUPER_ADMIN` y `USER_ROLES_MANAGE`. |
| Reemplazar los permisos de un rol | Rol `SUPER_ADMIN` y `ROLES_PERMISSIONS_MANAGE`. |
| Consultar Swagger UI y OpenAPI | Público en desarrollo; desactivado en `prod`. |

La API no utiliza sesiones: cada petición protegida debe incluir sus credenciales.
Los permisos se vuelven a consultar en cada autenticación; un cambio de permisos o roles
tiene efecto en la siguiente petición. No se emiten tokens JWT ni hay sesiones de login.

### Roles y permisos

Los roles se guardan en `roles`, las asignaciones a usuarios en `user_roles` y los permisos
de cada rol en la nueva tabla `role_permissions` (`role_id`, `permission`). Los códigos
permitidos están definidos en el enum `Permission`; no se crean códigos arbitrarios por API.
Un usuario acumula los permisos de todos sus roles. El nombre de un rol por sí solo no
otorga acceso al catálogo: la autorización comprueba sus permisos. Para administrar
cuentas y seguridad se exige además el rol `SUPER_ADMIN`; otorgar esos permisos a otro
rol no permite que el personal modifique cuentas ni escale privilegios.

| Rol inicial | Permisos |
| --- | --- |
| `SUPER_ADMIN` | Tu cuenta: todos los permisos y acceso a la gestión de cuentas, roles y permisos. |
| `ADMIN` | Personal del laboratorio: `CATALOG_READ_DRAFTS`, `CATALOG_CREATE`, `CATALOG_UPDATE`, `CATALOG_DELETE` y `CATALOG_PUBLISH`. |

Los pacientes no requieren cuenta ni rol. `ADMIN` unifica al administrador de catálogo
y al personal de laboratorio; no puede crear cuentas, asignarse roles ni modificar permisos.

Los roles nuevos se crean sin permisos. Para configurar un usuario desde Swagger:

1. Inicia sesión con el email y contraseña del superadministrador inicial y autoriza su token Bearer.
2. Crea un usuario mediante `POST /api/v1/users`.
3. Consulta los roles existentes y elige `ADMIN` para el personal del laboratorio.
4. Define los permisos del rol con `PUT /api/v1/roles/{roleId}/permissions`.
5. Asigna el rol con `PUT /api/v1/users/{userId}/roles/{roleId}`.
6. Inicia sesión con el nuevo usuario, autoriza su token y consulta `GET /api/v1/auth/me`.

El reemplazo de permisos recibe, por ejemplo:

```json
{
  "permissions": ["CATALOG_CREATE", "CATALOG_UPDATE"]
}
```

Es un reemplazo completo: los permisos no incluidos se retiran. Para vaciar el rol,
envía `{"permissions": []}`. La lectura requiere `ROLES_READ` y la escritura requiere
`ROLES_PERMISSIONS_MANAGE`; un editor del catálogo no puede otorgarse más permisos.

| Endpoint | Uso |
| --- | --- |
| `GET /api/v1/auth/me` | Email, roles y permisos efectivos del usuario autenticado. |
| `GET /api/v1/permissions` | Códigos y descripciones disponibles; requiere `ROLES_READ`. |
| `GET /api/v1/roles/{roleId}/permissions` | Permisos del rol; requiere `ROLES_READ`. |
| `PUT /api/v1/roles/{roleId}/permissions` | Reemplazar permisos; requiere `ROLES_PERMISSIONS_MANAGE`. |

Un usuario autenticado sin el permiso o rol requerido recibe `403`; credenciales incorrectas,
una cuenta inactiva o ausencia de autenticación en una ruta protegida producen `401`.

Flyway crea las tablas del modelo en una base vacía. Mantén Hibernate en `validate`; no uses `update`, `create` ni `create-drop` junto a las migraciones.

### Categorías y tipos de muestra

V4 carga Hematología, Bioquímica, Inmunología y serología, Microbiología, Parasitología,
Uroanálisis y Coagulación. La comparación de nombres ignora mayúsculas, espacios en los
extremos y tildes. Conserva los IDs, nombres y descripciones existentes. No fusiona ni elimina posibles duplicados anteriores.

V7 asigna los códigos `HEMATOLOGY`, `BIOCHEMISTRY`, `IMMUNOLOGY_SEROLOGY`, `MICROBIOLOGY`,
`PARASITOLOGY`, `URINALYSIS` y `COAGULATION` a las categorías principales. Los códigos
se conservan al cambiar el nombre. No guardan iconos, colores ni información de UI.

V6 carga Sangre total, Suero, Plasma, Orina, Heces, Saliva, Esputo e Hisopado. No asocia
muestras a pruebas automáticamente: esa selección se configura para cada prueba.

Las muestras exponen `id`, `name` y `description`. Las categorías incluyen además un
`code` de dominio de solo lectura para los registros principales; puede ser `null` en categorías personalizadas. La API acepta
`name` obligatorio y `description` opcional, ambos de hasta 255 caracteres. Los iconos,
colores y demás estilos se definen exclusivamente en el frontend; no se guardan en la
base de datos ni forman parte del contrato de la API.

`/sample-types` permite consultas públicas y CRUD protegido por `CATALOG_CREATE`,
`CATALOG_UPDATE` y `CATALOG_DELETE`, con auditoría transaccional igual que las categorías.
No se puede eliminar una muestra asociada a pruebas: devuelve `409` hasta retirar esas
asignaciones. Eliminar una prueba retira sus asignaciones, conservando el catálogo.

La creación y edición de pruebas aceptan `sampleTypeIds`, hasta 50 IDs positivos de
muestras existentes. Devuelven los IDs ordenados y sin duplicados. Omitir el campo
mantiene las asignaciones existentes (o ninguna al crear); `[]` las elimina explícitamente.
Un ID inexistente devuelve `404` sin cambios parciales. La relación se guarda en
`laboratory_analysis_sample_types` con clave primaria compuesta.

Ejemplo de los campos de una prueba:

```json
{
  "name": "Prueba del catálogo",
  "description": "Descripción de ejemplo",
  "analysisTypeId": 12,
  "sampleTypeIds": [4, 9]
}
```

Los IDs del ejemplo son ilustrativos: consulta `/analysis-types` y `/sample-types` para
obtener los IDs de cada entorno. La categoría y las muestras se seleccionan según el
catálogo real del laboratorio.

### Recursos principales

| Ruta | Identificador | Campos de escritura |
| --- | --- | --- |
| `/analysis-types` | Long | `name`, `description` |
| `/sample-types` | Long | `name`, `description` |
| `/laboratory-analyses` | UUID | `name`, `description`, `analysisTypeId`, `sampleTypeIds` |
| `/roles` | UUID | `name`, `description` |
| `/users` | UUID | `email`, `password`, `active` |

Cada recurso ofrece:

- `GET /recurso?page=0&size=20`: listar con paginación.
- `GET /recurso/{id}`: consultar.
- `POST /recurso`: crear; devuelve `201` y cabecera `Location`.
- `PUT /recurso/{id}`: reemplazar sus campos editables; devuelve `200`.
- `DELETE /recurso/{id}`: eliminar; devuelve `204`.

Los nombres son obligatorios. El análisis requiere un `analysisTypeId` existente.
Los roles requieren una descripción y un nombre único de hasta 20 caracteres.
Los usuarios requieren un email válido y único, contraseña de 12 a 128 caracteres y `active`.
El `PUT` de un usuario también requiere contraseña. Los IDs y timestamps son de solo lectura.

## Ciclo de vida de las pruebas

### Archivado y restauración de pruebas

`DELETE /api/v1/laboratory-analyses/{id}` archiva la prueba: responde `204` y conserva
el registro, su UUID, categoría, muestras, condiciones, indicaciones, interpretaciones,
visitas y auditoría. V10 agrega `archived_at`, inicialmente nulo, sin archivar datos existentes.
No se elimina contenido en cascada. Repetir el archivado es idempotente.

Los listados normales y los indicadores de catálogo cuentan solo pruebas activas.
Las archivadas no se exponen en la consulta pública, ni en sus detalles, ranking público
o registro de visitas. Las estadísticas históricas y el historial de auditoría se conservan.
Solo un `SUPER_ADMIN` con `CATALOG_READ_DRAFTS` puede consultarlas con
`GET /api/v1/laboratory-analyses?archived=true` y revisar sus detalles en modo de lectura.
No se permite modificar o publicar una prueba archivada ni editar o eliminar su contenido.

`PUT /api/v1/laboratory-analyses/{id}/restoration` restaura la prueba y responde `200`:
conserva sus relaciones y la devuelve a `DRAFT`, para revisarla antes de publicarla.
Archivar requiere `CATALOG_DELETE`; restaurar requiere además el rol `SUPER_ADMIN`.
El administrador de laboratorio ve la acción como **Eliminar prueba**: no tiene acceso
al listado de archivadas, sus detalles ni la restauración, incluso usando URLs directas.
Repetir una restauración no cambia
el estado de una prueba que ya estaba activa ni duplica el registro de auditoría.
Las acciones `ARCHIVE` y `RESTORE` registran actor, fecha, UUID y snapshots anteriores
y posteriores dentro de la misma transacción; si falla la auditoría, se revierte el cambio.

### Estado de publicación

Los identificadores `id` de las pruebas son UUID generados por el backend. Las rutas de
pruebas y los campos `analysisId` / `laboratoryAnalysisId` usan ese UUID como cadena;
los IDs de categorías, muestras y registros de contenido siguen siendo numéricos.
La migración V9 convierte las pruebas existentes y sus relaciones, visitas y referencias
de auditoría a UUID, incluidos los historiales de pruebas eliminadas. Conserva los
snapshots y las rutas originales de auditoría como evidencia histórica. No modifica
las migraciones anteriores. Las URLs antiguas con IDs numéricos dejan de ser válidas.

Las pruebas nacen con `status=DRAFT`. Solo usuarios con `CATALOG_READ_DRAFTS` pueden verlas
en los listados o acceder a sus detalles. Los pacientes y las cuentas sin ese permiso
solo reciben pruebas `PUBLISHED`; consultar un borrador o cualquiera de sus condiciones,
indicaciones o interpretaciones devuelve `404`, también mediante `HEAD`.

Para publicar una prueba, utiliza `PUT /api/v1/laboratory-analyses/{id}/publication`:

```json
{
  "status": "PUBLISHED"
}
```

La publicación requiere al menos una condición, una indicación y una interpretación
asociadas a esa misma prueba. Si falta alguna sección, la API devuelve `409 Conflict`
con un `ProblemDetail` que indica el contenido faltante, sin cambiar el estado ni
registrar una publicación en la auditoría. Volver a borrador no requiere ese contenido.

Para ocultarla, envía `{"status":"DRAFT"}` al mismo endpoint. Requiere `CATALOG_PUBLISH`,
disponible en los roles iniciales `ADMIN` y `SUPER_ADMIN`. El `PUT` normal de la prueba
no modifica su estado. Los cambios de publicación se aplican inmediatamente a todas
las consultas de la prueba y sus detalles. Editar una prueba publicada conserva su estado.

La nueva columna `laboratory_analysis.status` tiene valor predeterminado `DRAFT`.
Al actualizar una base anterior, sus pruebas quedan como borradores hasta publicarlas.
La columna forma parte de `V1__initial_schema.sql`. Una base existente debe incluir el esquema V1 antes de adoptar Flyway; el baseline no reconstruye versiones antiguas desconocidas.

Ejemplo de creación de un análisis:

```http
POST /api/v1/laboratory-analyses
Authorization: Bearer <accessToken>
Content-Type: application/json

{
  "name": "Hemograma",
  "description": "Análisis hematológico",
  "analysisTypeId": 1
}
```

### Detalles de los análisis

| Ruta | Campo de texto |
| --- | --- |
| `/laboratory-analyses/{analysisId}/conditions` | `condition` |
| `/laboratory-analyses/{analysisId}/indications` | `indication` |
| `/laboratory-analyses/{analysisId}/interpretations` | `interpretation` |

Ofrecen los mismos cinco métodos CRUD. Cada cuerpo de escritura contiene el campo de texto
obligatorio (máximo 157 caracteres) y `displayOrder`, entero obligatorio mayor o igual a cero.
El listado se ordena por `displayOrder` y luego por ID. Un detalle solo se puede consultar o
modificar dentro del análisis al que pertenece; una ruta con otro análisis devuelve `404`.

### Perfiles y asignaciones

| Ruta | Operaciones |
| --- | --- |
| `/users/{userId}/profile` | `GET`, `POST`, `PUT`, `DELETE` |
| `/users/{userId}/roles` | `GET` paginado |
| `/users/{userId}/roles/{roleId}` | `PUT` asignar, `DELETE` retirar |

El perfil utiliza el ID del usuario. Su escritura acepta `firstName` y `lastName` obligatorios,
y opcionalmente `documentType`, `documentNumber`, `phoneNumber`, `birthDate` (`YYYY-MM-DD`,
sin fechas futuras) y `profileImageUrl`. Solo puede existir un perfil por usuario.

Las asignaciones no reciben cuerpo. Asignar nuevamente la misma relación o retirar una
relación ya ausente devuelve `204`; el recurso padre debe existir. Los listados de asignaciones
devuelven los pares de IDs y se ordenan por el identificador del recurso asignado.

### Gestión transaccional de usuarios

La interfaz administrativa utiliza `/api/v1/user-management`. Los endpoints anteriores
de `/users` y perfiles conservan su contrato. Las operaciones nuevas son exclusivas de
`SUPER_ADMIN` y comprueban además los permisos indicados:

| Método y ruta | Permisos | Comportamiento |
| --- | --- | --- |
| `GET /user-management` | `USERS_READ` | Listado con perfil y roles, paginado. También admite `HEAD`. |
| `POST /user-management` | `USERS_CREATE` y `USER_ROLES_MANAGE` | Crea cuenta, perfil y asignaciones en una transacción. |
| `POST /user-management/{id}/invitation` | `USERS_CREATE` y `USER_ROLES_MANAGE` | Reenvía una invitación pendiente e invalida el enlace anterior. |
| `PUT /user-management/{id}` | `USERS_UPDATE` y `USER_ROLES_MANAGE` | Actualiza los datos sin exigir cambio de contraseña. |
| `DELETE /user-management/{id}` | `USERS_DELETE` y `USER_ROLES_MANAGE` | Retira asignaciones y perfil, y elimina la cuenta en una transacción. |

El listado acepta `search` (hasta 150 caracteres, nombre completo o correo), `active`
(`true`/`false`), `roleId` (UUID), `page` y `size`. La búsqueda es insensible a mayúsculas
y trata `%`, `_` y `!` como caracteres literales. Se ordena por fecha de creación
descendente e ID ascendente. La respuesta usa `PageResponse` y cada usuario incluye
`id`, `firstName`, `lastName`, `email`, `active`, `createdAt`, `roles: [{id,name}]` e
`invitationPending`.
Las cuentas antiguas sin perfil devuelven nombres nulos, sin impedir su edición.

Crear y editar reciben `firstName`, `lastName`, `email` y `roleIds`. `active` y `password`
son opcionales para compatibilidad con clientes anteriores. Las cuentas se crean siempre
activas. Si no se proporciona contraseña, se genera una credencial de 256 bits aleatorios,
se guarda únicamente su hash y nunca se devuelve. Se envía un correo con un enlace de
un solo uso para establecer la contraseña en `/crear-contrasena` del frontend.
`POST /api/v1/auth/password-setup` recibe el token y la nueva contraseña, sin requerir
sesión. La invitación vence en 24 horas por defecto y puede reenviarse después de un
minuto; un reenvío invalida la anterior. Si SMTP falla, la creación completa se revierte.
En una edición, omitir `active` conserva el estado y `password=null` o ausente conserva
el hash y las sesiones. Una contraseña explícita admite 12 a 128 caracteres y cambiarla
invalida los tokens existentes. No se devuelven contraseñas ni hashes. Un rol inexistente o campos inválidos
devuelven `400`; correo duplicado devuelve `409`. La actualización del perfil conserva
documento, teléfono, fecha de nacimiento e imagen existentes.

El servicio reutiliza la auditoría de cuentas, perfiles y asignaciones, con rollback
conjunto. La eliminación conserva el historial; no se permite eliminar o desactivar la
cuenta propia ni retirarle su rol `SUPER_ADMIN` (`409`). Todas las respuestas exitosas
usan `Cache-Control: no-store`. V11 agrega la tabla de invitaciones.

### Paginación y errores

`page` comienza en cero. `size` debe estar entre 1 y 100. Los listados principales se ordenan por ID.

```json
{
  "content": [],
  "page": 0,
  "size": 20,
  "totalElements": 0,
  "totalPages": 0
}
```

Los errores manejados por `ApiExceptionHandler` usan `application/problem+json`.
Los estados principales son:

- `400`: JSON, parámetros o campos inválidos; la validación de campos incluye `errors`.
- `401`: credenciales ausentes o incorrectas.
- `403`: cuenta autenticada sin el permiso requerido.
- `404`: recurso o relación padre inexistente.
- `409`: duplicados o eliminación de un recurso todavía referenciado.

Los errores de login y de autenticación Bearer usan Problem Detail con mensajes genéricos.
`429` indica demasiados intentos de login; `Retry-After` indica los segundos de espera.

No se eliminan automáticamente los recursos asociados: retira primero perfiles o asignaciones
que dependan del recurso. Las pruebas se archivan y conservan sus detalles y relaciones.

## Indicadores del dashboard

`GET /api/v1/statistics/dashboard` requiere Bearer y rol `SUPER_ADMIN` (también para `HEAD`).
Devuelve `Cache-Control: no-store`, conteos globales y series agregadas para los gráficos:

```json
{
  "totalTests": 48,
  "publishedTests": 36,
  "draftTests": 12,
  "activeUsers": 8,
  "visitsLast30Days": 1248,
  "testsByCategory": [
    { "categoryId": 1, "name": "Hematología", "totalTests": 48 }
  ],
  "mostViewed": [
    { "analysisId": "d04de721-d99a-4a7b-a967-4ddc80b54da3", "name": "Hemograma", "visits": 800, "uniqueVisitors": 600 }
  ]
}
```

Los valores del ejemplo son ilustrativos. Las pruebas incluyen borradores y publicadas;
los usuarios activos incluyen todas las cuentas habilitadas, incluso superadministradores.
Las visitas son aperturas contabilizadas (no visitantes únicos) en los últimos 30 días
calendario, incluido hoy, usando `app.statistics.zone` (`America/Lima` por defecto).
Se reutilizan los registros y la deduplicación de estadísticas de visitas. Si el frontend
todavía no envía eventos de apertura, este indicador será cero. Todos los conteos se leen
en una transacción de solo lectura con aislamiento `REPEATABLE_READ`.

`testsByCategory` agrupa todas las pruebas por ID de categoría, incluidas las que están en
borrador; solo devuelve categorías con pruebas. Los registros sin categoría se agrupan
con `categoryId=null` y nombre `Sin categoría`. La suma coincide con `totalTests`.
`mostViewed` devuelve hasta ocho pruebas del mismo período, ordenadas por visitas
descendentes e ID ascendente en empates. Reutiliza las estadísticas existentes y conserva
el último nombre registrado de pruebas eliminadas. Sin datos, ambas listas están vacías.

## Estadísticas de visitas

El backend registra aperturas de indicaciones que el frontend comunica expresamente.
Consultar una prueba mediante `GET` no incrementa el contador; tampoco se registra una
visita por cada sección cargada. La unidad de conteo es la apertura de
la pantalla de indicaciones de una prueba.

### Registrar una apertura

Endpoint público, disponible únicamente para pruebas con `status=PUBLISHED`:

```http
POST /api/v1/laboratory-analyses/d04de721-d99a-4a7b-a967-4ddc80b54da3/views
Content-Type: application/json

{
  "visitorId": "7ee038fb-e345-46df-a4f4-f786df240ec6"
}
```

Devuelve `204` sin cuerpo tanto si cuenta la visita como si la descarta por repetida.
Un UUID inválido o ausente devuelve `400`; una prueba inexistente o en borrador devuelve `404`.
No se acepta una fecha enviada por el cliente: el backend genera `viewedAt`.

Se cuenta como máximo una apertura por navegador y prueba durante los 30 minutos siguientes
a la última apertura contabilizada. Las recargas descartadas no prolongan esa ventana;
al cumplirse exactamente 30 minutos puede contarse una nueva visita. La comprobación y
el registro se realizan en una transacción con bloqueo de la fila de la prueba en la base
de datos, evitando duplicados por peticiones simultáneas y entre instancias del backend.

### Integración con el frontend

Llama a esta función cuando hayas cargado y mostrado correctamente la pantalla de
indicaciones. El frontend debe conservar el mismo identificador para las distintas
pruebas y visitas del navegador:

```javascript
async function registerAnalysisView(analysisId) {
  try {
    const key = "acapulco.visitorId";
    let visitorId = localStorage.getItem(key);

    if (!visitorId) {
      visitorId = crypto.randomUUID();
      localStorage.setItem(key, visitorId);
    }

    const response = await fetch(`/api/v1/laboratory-analyses/${analysisId}/views`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ visitorId })
    });

    if (!response.ok) throw new Error("No se pudo registrar la visita");
  } catch {
    console.warn("Las estadísticas de esta apertura no pudieron registrarse.");
  }
}
```

El ejemplo utiliza el mismo origen o un proxy hacia la API. Si el frontend se publica en
otro origen, configura su URL de API y el acceso CORS para ese origen. Un fallo al registrar
la estadística no impide mostrar las indicaciones. Este repositorio contiene el backend;
el frontend debe invocar el endpoint para que comiencen a aparecer visitas.

### Consultar estadísticas

Solo `SUPER_ADMIN` puede consultar:

```http
GET /api/v1/statistics/views?from=2026-11-01&to=2026-11-30
GET /api/v1/statistics/views?analysisId=d04de721-d99a-4a7b-a967-4ddc80b54da3&from=2026-11-29&to=2026-11-29
```

| Parámetro | Uso |
| --- | --- |
| `from` | Primer día incluido, formato `YYYY-MM-DD`. Por defecto, 29 días antes de `to`. |
| `to` | Último día incluido. Por defecto, el día actual en Lima. |
| `analysisId` | Opcional: limitar a una prueba, incluso si ya fue eliminada. |
| `limit` | Cantidad máxima de pruebas en el ranking: de 1 a 100, por defecto 10. |

El período admite hasta 366 días. Se interpreta en `America/Lima`, configurable con
`app.statistics.zone`. Ambos días extremos se incluyen completos. Para consultar un
solo día, usa la misma fecha en `from` y `to`.

Respuesta de ejemplo:

```json
{
  "from": "2026-11-01",
  "to": "2026-11-30",
  "timezone": "America/Lima",
  "visits": 850,
  "uniqueVisitors": 320,
  "mostViewed": [
    {
      "analysisId": "d04de721-d99a-4a7b-a967-4ddc80b54da3",
      "name": "Glucosa",
      "visits": 180,
      "uniqueVisitors": 95
    }
  ]
}
```

`visits` cuenta las aperturas aceptadas después de aplicar la ventana de 30 minutos.
`uniqueVisitors` cuenta identificadores distintos en todo el período y conjunto de pruebas,
sin sumar dos veces un navegador que consulta varias pruebas. El ranking se ordena por
visitas descendentes y luego por ID de prueba; el total incluye todas las pruebas aunque
el ranking esté limitado. Sin visitas se devuelven ceros y una lista vacía.

### Almacenamiento y alcance

La tabla `analysis_views` guarda ID, prueba, nombre de la prueba al registrar la visita,
UUID del navegador y fecha UTC. No guarda IP, email, contraseña ni identificadores de
cuentas. Las respuestas estadísticas no exponen los UUID de los visitantes.

Los registros se conservan si se elimina una prueba. El ranking usa el nombre actual
cuando la prueba existe, o el nombre de su última visita registrada cuando fue eliminada.
Las visitas se guardan por separado de la auditoría y no generan entradas en `audit_logs`.
Flyway crea la tabla y sus índices con `V1__initial_schema.sql`.

Los visitantes únicos son una estimación de navegadores, no un conteo exacto de personas:
cambiar de dispositivo o borrar el almacenamiento genera otra identidad. Las métricas
dependen de los eventos enviados por el cliente y pueden incluir tráfico automatizado
o pruebas manuales realizadas contra el endpoint público.

## Historial de auditoría

La tabla `audit_logs` conserva los cambios confirmados del backend:

- Creación, actualización y eliminación de áreas, pruebas y sus detalles.
- Publicación y ocultamiento de pruebas.
- Creación, edición, desactivación y eliminación de cuentas, y cambios de perfiles.
- Asignación o retiro de roles, modificación de roles y reemplazo de permisos.
- Inicialización de seguridad y conversión de roles anteriores, con actor `SYSTEM`.

Cada entrada contiene fecha y hora UTC (`occurredAt`), UUID y email del actor,
sus roles en ese momento, acción, recurso, identificador, valores anteriores y nuevos,
y método y ruta HTTP. `analysisId` vincula los cambios de una prueba y de todos sus detalles.
Los procesos internos sin petición HTTP se registran como `SYSTEM`, sin método ni ruta.

El cambio y la auditoría se guardan en la misma transacción: si hay un error o rollback,
ambos se revierten. Los cambios fallidos no aparecen como operaciones exitosas. Repetir
una asignación ya existente, retirar una asignación ausente, publicar en el mismo estado
o enviar los mismos permisos no genera entradas adicionales.

### Consulta del historial

Solo `SUPER_ADMIN` puede consultar estos endpoints, incluso si otro rol tiene todos los
permisos del catálogo. La API no ofrece operaciones para crear, editar ni borrar entradas
de auditoría.

| Endpoint | Uso |
| --- | --- |
| `GET /api/v1/audit-logs` | Historial paginado, del evento más reciente al más antiguo. |
| `GET /api/v1/audit-logs/{id}` | Consultar una entrada. |

Filtros opcionales, combinables:

| Parámetro | Ejemplo o significado |
| --- | --- |
| `resource` | `analysis-types`, `laboratory-analyses`, `laboratory-analysis-indications`, `users`, `user-profiles`, `roles`, `role-permissions`, `user-roles` o `security-policy`. |
| `resourceId` | ID del recurso; para asignaciones de roles, `userId:roleId`. |
| `analysisId` | UUID de una prueba: incluye cambios de la prueba y de sus tres tipos de detalle. |
| `actorId` | UUID de quien hizo el cambio. |
| `action` | `CREATE`, `UPDATE`, `DELETE`, `ARCHIVE`, `RESTORE`, `PUBLISH`, `UNPUBLISH`, `ASSIGN_ROLE`, `REVOKE_ROLE`, `UPDATE_PERMISSIONS`, `INITIALIZE_SECURITY`, `MIGRATE_ROLES` o `SET_PASSWORD`. |
| `from`, `to` | Fechas ISO 8601 con zona, por ejemplo `2026-11-29T00:00:00Z`; límites inclusivos. |
| `page`, `size` | Página desde cero y tamaño entre 1 y 100. |

Ejemplos:

```http
GET /api/v1/audit-logs?analysisId=d04de721-d99a-4a7b-a967-4ddc80b54da3&page=0&size=20
GET /api/v1/audit-logs?resource=users&resourceId=<uuid>
GET /api/v1/audit-logs?action=UPDATE_PERMISSIONS
```

Dentro de cada entrada, `beforeValues` y `afterValues` son objetos JSON; en una creación
el anterior es `null`, y en una eliminación el nuevo es `null`. En una edición de área,
por ejemplo, permiten comparar el nombre y descripción anteriores con sus nuevos valores.

### Datos excluidos y conservación

El historial no guarda contraseñas, hashes, cabeceras de autorización ni cuerpos de solicitud.
`credentialsChanged=true` indica que una creación o actualización de usuario incluyó la
asignación de contraseña, sin conservar su valor. En perfiles solo se registran `userId`,
`firstName` y `lastName`; se excluyen documento, teléfono, fecha de nacimiento e imagen.

Los identificadores de actor y recurso se conservan como valores sin claves foráneas:
eliminar un usuario o una prueba no borra su historial. Los permisos de un rol también
se incluyen en sus snapshots, por lo que quedan disponibles tras eliminarlo.

Esta auditoría registra cambios realizados por los servicios de la aplicación desde su
incorporación. Las consultas, autenticaciones y modificaciones directas por SQL no forman
parte de este historial. El acceso directo a la base requiere sus propios controles para
proteger los registros frente a cambios fuera de la API.

Flyway crea `audit_logs` y sus índices con `V1__initial_schema.sql`. Los cambios previos
a la incorporación de auditoría no se reconstruyen automáticamente.

## Estructura del código

### Relaciones entre entidades

El diagrama representa las relaciones de las entidades JPA actuales. `||` significa
exactamente uno; `o|` (o `|o`, según el extremo) significa cero o uno; `o{` significa cero o muchos.

```mermaid
erDiagram
    AnalysisType |o--o{ LaboratoryAnalysis : clasifica
    LaboratoryAnalysis }o--o{ SampleType : admite
    LaboratoryAnalysis |o--o{ LaboratoryAnalysisCondition : tiene
    LaboratoryAnalysis |o--o{ LaboratoryAnalysisIndication : tiene
    LaboratoryAnalysis |o--o{ LaboratoryAnalysisInterpretation : tiene
    User ||--o| UserProfile : tiene
    User ||--o{ UserRole : tiene_asignaciones
    Role ||--o{ UserRole : tiene_asignaciones
    Role ||--o{ role_permissions : concede
```

| Relación | Explicación |
| --- | --- |
| `AnalysisType` → `LaboratoryAnalysis` | Un tipo agrupa muchos análisis. Cada análisis referencia como máximo un tipo mediante `analysis_type_id`. La API exige un tipo al guardar el análisis. |
| `LaboratoryAnalysis` → condiciones, indicaciones e interpretaciones | Un análisis puede tener varios registros de cada detalle; cada uno tiene su propio ID y `display_order`. La columna `laboratory_analysis_id` indica a qué análisis pertenece. |
| `User` → `UserProfile` | Un usuario puede tener cero o un perfil. Cada perfil pertenece exactamente a un usuario y comparte su identificador mediante `user_id` y `@MapsId`. |
| `User` ↔ `Role` | Relación muchos a muchos mediante `UserRole`: un usuario puede tener varios roles y cada rol puede asignarse a varios usuarios. |
| `Role` → `role_permissions` | Cada rol guarda un conjunto de códigos de permiso mediante `@ElementCollection`; cada combinación de rol y permiso es única. |

La tabla de unión de usuarios y roles tiene una clave primaria compuesta que evita repetir una asignación:

- `user_roles`: (`user_id`, `role_id`).

`UserRoleId` representa esa clave con `@IdClass`; no es una entidad ni una tabla adicional.
Los IDs de usuarios, roles y pruebas son UUID. Los IDs de categorías, tipos de muestra,
detalles, visitas y auditoría son numéricos (`Long`).

En JPA, el lado con `@ManyToOne` y `@JoinColumn` mantiene la clave foránea; el lado
`@OneToMany(mappedBy = "...")` permite navegar la misma relación desde el padre.
Por ejemplo, `LaboratoryAnalysis.analysisType` referencia un tipo de análisis,
y `AnalysisType.laboratoryAnalyses` permite acceder a los análisis de ese tipo.

Las relaciones hacia el tipo y desde los detalles al análisis permiten `null` en las
anotaciones JPA actuales; por eso el diagrama muestra cero o uno en ese extremo.
La API sí exige el tipo de análisis y asigna el padre de cada detalle desde la URL.
No hay una clave foránea directa entre usuarios y análisis. La autoría y los cambios
realizados por la aplicación se consultan mediante `audit_logs`. Los recursos asociados no se eliminan en cascada;
los permisos de un rol, al ser una colección de valores, se eliminan con ese rol.

### Paquetes

```text
src/main/java/com/adarksolutions/acapulco_indications/
├── audit/          Acciones y grabación transaccional de auditoría
├── config/         Seguridad y documentación OpenAPI
├── controller/     Endpoints HTTP por recurso
├── dto/
│   ├── request/    Datos de entrada y validaciones
│   ├── response/   Datos de salida
│   └── PageResponse.java
├── entity/         Entidades JPA y claves compuestas
├── exception/      Manejo centralizado de errores
├── repository/     Acceso a datos con Spring Data JPA
├── security/       Catálogo de permisos y autenticación desde la base de datos
└── service/        Operaciones de negocio y transacciones
```

## Compilación y pruebas

```powershell
# Limpiar y compilar
.\mvnw.cmd clean compile

# Generar el JAR y ejecutar las pruebas
.\mvnw.cmd clean verify
```

Las pruebas usan H2 en memoria, credenciales de prueba y peticiones HTTP al servidor real
en un puerto aleatorio; no necesitan PostgreSQL.
Cubren CRUD, validación, relaciones, permisos, contraseñas y Swagger/OpenAPI.
`ProductionProfileIntegrationTests` comprueba el perfil `prod` contra una base aislada:
aplica las migraciones, conserva `ddl-auto=validate`, no crea cuentas de prueba y
desactiva HTTP Basic y las rutas Swagger/OpenAPI.
`AuthorizationIntegrationTests` comprueba acceso por permisos, cuentas inactivas,
cambios de contraseña, revocación y bloqueo de escalamiento de privilegios.
También verifica snapshots, acceso al historial, privacidad, publicación y rollback conjunto
de auditoría y datos de negocio.
`ViewStatisticsIntegrationTests` comprueba visitas públicas, deduplicación concurrente,
ventanas de 30 minutos, visitantes únicos, filtros de fechas en Lima y acceso privado a estadísticas.

```powershell
.\mvnw.cmd test
```

Para generar el JAR después de ejecutar las pruebas:

```powershell
.\mvnw.cmd -DskipTests package
```

El JAR queda en `target/`. El empaquetado de Spring Boot excluye DevTools y no incluye
los archivos `.env` ni las clases de prueba. Para comprobar la imagen de Vercel,
seguir los comandos Docker de [PRODUCTION.md](PRODUCTION.md).

## Problemas frecuentes

### Invitaciones para crear contraseña con Gmail

Al crear un usuario desde Superadmin sin contraseña manual, se genera una credencial
aleatoria que no se entrega al administrador y se envía un correo de bienvenida con
el botón **Crear mi contraseña**. El correo utiliza el logo y la identidad de ADARK
Solutions e incluye una alternativa de texto plano. La página pública es `/crear-contrasena` y solo pide
la contraseña y su confirmación. No inicia sesión automáticamente.

Configurar en el `.env` local o en el gestor de secretos del despliegue:

```dotenv
MAIL_HOST=smtp.gmail.com
MAIL_PORT=587
MAIL_USERNAME=cuenta-remitente@gmail.com
MAIL_PASSWORD=contraseña-de-aplicacion-de-google
MAIL_FROM=cuenta-remitente@gmail.com
APP_PUBLIC_URL=https://dominio-del-frontend
INVITATION_LIFETIME=PT24H
```

Usar una [contraseña de aplicación de Google](https://support.google.com/accounts/answer/185833)
de una cuenta con verificación en dos pasos; no usar la contraseña normal de Gmail.
`APP_PUBLIC_URL` debe ser el origen del frontend, sin ruta, parámetros ni fragmento.
Solo se admite HTTP para localhost o 127.0.0.1 durante pruebas locales. SMTP exige STARTTLS.

La migración V11 agrega `password_setup_invitations`. Aplicarla mediante Flyway en el
despliegue autorizado; las pruebas la verifican en H2 en memoria y no modifican la base
de negocio. Las cuentas anteriores no reciben invitaciones retroactivamente.

Los enlaces duran 24 horas por defecto, son de un solo uso y solo se almacena su hash.
El token se transporta en el fragmento de la URL y la página lo retira del historial al
abrirse. Si se recarga la página, volver a abrir el enlace del correo. La contraseña debe
tener entre 12 y 128 caracteres. Al guardarla se invalida el enlace y cualquier sesión
anterior por el cambio de huella de credenciales; la auditoría registra `SET_PASSWORD`
sin contraseña ni token.

En Usuarios, **Contraseña pendiente** identifica cuentas con invitación pendiente.
El botón de correo permite reenviar después de un minuto e invalida el enlace anterior.
Un enlace usado, una cuenta desactivada o un cambio de correo/credenciales impide usar
la invitación anterior. Reenviar no permite restablecer contraseñas ya elegidas.

Si falla el envío SMTP, la creación completa se revierte y el formulario permite volver
a intentar. La aceptación por Gmail no garantiza entrega a la bandeja de entrada; revisar
Spam. Un fallo después de aceptar el correo pero antes de confirmar la transacción puede
dejar un enlace inválido; solo el registro confirmado permite usarlo.

`PasswordSetupIntegrationTests`, `InvitationMailerTests` y `ManagedUserIntegrationTests`
usan remitentes simulados, nunca Gmail real.

| Problema | Qué revisar |
| --- | --- |
| Swagger no abre | Comprobar el puerto HTTP y el perfil activo; está desactivado en `prod`. |
| PostgreSQL rechaza la conexión | Verificar host, puerto, TLS, credenciales y acceso desde Vercel en `DB_URL`. |
| La base no existe | Crea la base indicada en `DB_URL`. |
| Falla la autenticación de PostgreSQL | Revisa `DB_USERNAME` y `DB_PASSWORD`. |
| Faltan tablas al iniciar | Revisa el historial Flyway y la compatibilidad con V1 si estás adoptando una base existente. |
| Falla la inicialización administrativa | En una base sin usuarios, configura `ADMIN_EMAIL` y `ADMIN_PASSWORD` de al menos 12 caracteres. |
| La API devuelve `401` | Revisa el email, contraseña y estado activo del usuario; usa **Authorize** en Swagger. |
| La API devuelve `403` | Asigna al usuario un rol que contenga el permiso requerido. |
| La API devuelve `409` al eliminar | Retira primero los recursos dependientes. |
