# Backend Spring Boot en Vercel

Vercel puede ejecutar este backend como una función basada en un contenedor OCI.
El archivo `Dockerfile.vercel` compila con Java 25 y Maven, y entrega únicamente el
JAR ejecutable y el JRE. La imagen final se ejecuta con un usuario sin privilegios.

Crear un proyecto de Vercel independiente del frontend, seleccionar esta carpeta como
**Root Directory** y el framework **Container**. `vercel.json` declara el framework,
el perfil `prod` y el puerto 8080. No definir comandos de instalación o build de Node
para este proyecto. El build de la imagen no necesita conectarse a la base de datos.

Referencias: [Container Runtime](https://vercel.com/docs/functions/runtimes/container)
y [Docker en Vercel](https://vercel.com/kb/guide/does-vercel-support-docker-deployments).
El Container Runtime está en beta; comprobar su disponibilidad y límites en la cuenta
antes de publicar. Docker es necesario para validar la imagen localmente.

## Variables del proyecto

Usar `.env.production.example` como lista de variables; completar los valores en
Vercel. Los archivos locales `.env`, `.env.prod` y `.env.test` no se envían ni se
copian a la imagen.

| Variable | Uso |
| --- | --- |
| `DB_URL` | URL JDBC del PostgreSQL externo, incluyendo TLS según el proveedor |
| `DB_USERNAME`, `DB_PASSWORD` | Credenciales de la base de producción |
| `DB_POOL_MAX_SIZE` | Máximo de conexiones por instancia; por defecto 5 |
| `MAIL_HOST`, `MAIL_PORT` | Servidor SMTP y puerto STARTTLS; Gmail usa 587 |
| `MAIL_USERNAME`, `MAIL_PASSWORD` | Cuenta remitente y contraseña de aplicación |
| `MAIL_FROM` | Remitente autorizado; para Gmail, la misma cuenta |
| `APP_PUBLIC_URL` | Origen HTTPS estable del frontend, sin ruta |
| `AUTH_TOKEN_LIFETIME` | Por defecto `PT30M` |
| `INVITATION_LIFETIME` | Por defecto `PT24H` |

PostgreSQL debe ser un servicio externo persistente. Ajustar el límite de conexiones
del proveedor considerando que Vercel puede crear varias instancias del backend.
Reservar un ambiente y una base separados para previews.

## Primer arranque y migraciones

El perfil `prod` fuerza Hibernate a `validate`, impide el baseline automático,
desactiva HTTP Basic, las cuentas de laboratorio y Swagger. Flyway aplica las
migraciones versionadas al arrancar. V9 es una migración Java que convierte las
pruebas y sus referencias a UUID; debe conservarse junto con V1–V11.

Antes del primer despliegue contra una base existente, disponer de respaldo y revisar
su historial Flyway. No modificar migraciones aplicadas ni usar `ddl-auto=update`.
Las pruebas locales solo utilizan H2 o un PostgreSQL descartable explícitamente indicado.

En una base nueva, para crear el primer superadmin configurar temporalmente:

```dotenv
BOOTSTRAP_ADMIN_ENABLED=true
ADMIN_EMAIL=<correo-del-administrador>
ADMIN_PASSWORD=<contraseña-aleatoria-de-al-menos-12-caracteres>
```

Después de comprobar el acceso, volver a `BOOTSTRAP_ADMIN_ENABLED=false` y retirar
`ADMIN_PASSWORD` de las variables. En una base que ya tiene administrador no se
necesita habilitar esta inicialización. Las cuentas de laboratorio permanecen
desactivadas con el perfil `prod`.

## Verificación y entrega

```sh
./mvnw verify
docker build -f Dockerfile.vercel -t acapulco-api .
docker run --rm --env-file <archivo-privado-de-produccion> -p 8080:8080 acapulco-api
```

En Windows, usar `mvnw.cmd`. El comando Docker de arranque se debe ejecutar únicamente
contra la base autorizada para ese ambiente: el arranque aplica migraciones.

La suite incluye migraciones desde cero y con datos existentes, autenticación,
permisos, invitaciones y el perfil `prod`. Comprobar una consulta pública y un login
con el dominio final. Después configurar en el frontend:

```dotenv
BACKEND_API_URL=https://<dominio-produccion-backend>/api/v1
```

El inicio de una instancia incluye Spring y la validación de migraciones; comprobar
el tiempo de arranque y los límites de memoria con el tráfico esperado. Los límites
de intentos en memoria se aplican por instancia, no globalmente entre instancias.
