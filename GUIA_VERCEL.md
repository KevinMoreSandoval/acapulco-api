# Guía de despliegue: Vercel + Neon

Esta guía publica la web y la API en **dos proyectos de Vercel** y utiliza la base de
Neon que ya existe. Las contraseñas se toman de los archivos privados locales y se
registran en Vercel; no deben copiarse a este documento ni a GitHub.

El dominio indicado para la web es
[acapulco-indications.vercel.app](https://acapulco-indications.vercel.app/test-indications).
Para los enlaces de invitación del backend, utilizar
`APP_PUBLIC_URL=https://acapulco-indications.vercel.app`, sin `/test-indications`.

## 1. Identificar los repositorios

| Aplicación | Repositorio | Rama | Framework en Vercel |
| --- | --- | --- | --- |
| Web | `KevinMoreSandoval/acapulco-indications` | `main` | Next.js |
| API | `KevinMoreSandoval/acapulco-api` | `main` | Container |

Cada repositorio contiene su proyecto en la raíz: dejar **Root Directory** en `./`.
Si en otro momento se usa un único repositorio con ambas carpetas, seleccionar
`lab-indications` para la web y `acapulco-indications` para la API.

El backend utiliza `Dockerfile.vercel` y `vercel.json`. Vercel admite servidores HTTP
en contenedores OCI mediante su [Container Runtime](https://vercel.com/docs/functions/runtimes/container),
actualmente en beta. Confirmar que la cuenta ofrece ese framework antes de continuar.

## 2. Publicar primero la web para obtener su dominio

Si la web ya está creada en el proyecto `acapulco-indications`, conservar ese proyecto
y continuar con el paso 3. No hace falta crear otra web. Los siguientes pasos permiten
repetir la configuración en una cuenta o entorno nuevo.

1. Entrar en Vercel con la cuenta que tiene acceso a los repositorios.
2. Elegir **Add New → Project** e importar `acapulco-indications`.
3. Confirmar el framework **Next.js**, la rama de producción `main` y la raíz `./`.
4. En los ajustes de compilación utilizar:

   | Ajuste | Valor |
   | --- | --- |
   | Node.js | `24.x` |
   | Install Command | `npm ci` |
   | Build Command | `npm run build` |
   | Output Directory | Valor automático de Next.js |

5. Configurar `BACKEND_API_TIMEOUT_MS=30000` para **Production**.
6. Dejar `BACKEND_API_URL` sin configurar por ahora: se completará al publicar la API.
7. Pulsar **Deploy** y guardar el dominio estable de producción asignado a la web.

Dominio de producción indicado para este proyecto:

```text
https://acapulco-indications.vercel.app
```

La compilación puede terminar sin la URL de la API. Mientras esa variable no esté
configurada, las pantallas que necesitan datos mostrarán un error; se completará la
conexión en el paso 5. Las fuentes Poppins ya están incluidas en el proyecto.

## 3. Configurar la API y la conexión a Neon

1. Crear otro proyecto en Vercel e importar `acapulco-api`.
2. Seleccionar **Container**, rama de producción `main` y raíz `./`.
3. Conservar la configuración de `Dockerfile.vercel`; no configurar `npm install`,
   `npm run build` ni un directorio de salida de Next.js para la API.
4. Registrar las siguientes variables en **Production** antes del primer despliegue.

### Base de datos y ejecución

| Variable | Valor o procedencia |
| --- | --- |
| `SPRING_PROFILES_ACTIVE` | `prod`; también está declarado en `vercel.json`. |
| `PORT` | `8080`; también está declarado en `vercel.json`. |
| `DB_URL` | Copiar el valor JDBC de `acapulco-indications/.env.prod`. |
| `DB_USERNAME` | Copiar de `.env.prod`. |
| `DB_PASSWORD` | Copiar de `.env.prod` como secreto. |
| `DB_POOL_MAX_SIZE` | `5`. |

La URL `DB_URL` debe comenzar con `jdbc:postgresql://`. El usuario y la contraseña van
en sus variables separadas. Ejemplo sin credenciales:

```text
jdbc:postgresql://<host-neon>:5432/neondb?sslmode=require&channelBinding=require
```

No pegar la cadena completa `postgresql://usuario:contraseña@host/...` en `DB_URL`.
El archivo privado ya tiene la conversión al formato JDBC.

### Único superadmin inicial

| Variable | Valor o procedencia |
| --- | --- |
| `BOOTSTRAP_ADMIN_ENABLED` | `true` únicamente para esta inicialización. |
| `ADMIN_EMAIL` | Copiar de `.env.prod`. |
| `ADMIN_PASSWORD` | Copiar de `.env.prod` como secreto. |
| `BOOTSTRAP_LAB_ADMIN_ENABLED` | `false`. |
| `AUTH_BASIC_ENABLED` | `false`. |
| `AUTH_TOKEN_LIFETIME` | `PT30M`. |

En una base vacía, la inicialización crea un usuario con rol `SUPER_ADMIN`. No crea
la cuenta ADMIN de pruebas. Los roles del sistema son registros distintos de las
cuentas de usuario y pueden existir aunque no tengan usuarios asignados.

Si ya hay usuarios, el bootstrap conserva las cuentas existentes y no crea otra.
Esta inicialización no limita permanentemente cuántos superadmins puede administrar
la aplicación: la autorización normal para asignar roles sigue vigente.

### Correo de invitaciones

| Variable | Valor o procedencia |
| --- | --- |
| `MAIL_HOST` | `smtp.gmail.com`, si se utiliza Gmail. |
| `MAIL_PORT` | `587`. |
| `MAIL_USERNAME` | Correo remitente configurado en el `.env` local. |
| `MAIL_PASSWORD` | Contraseña de aplicación de esa misma cuenta, tomada del `.env` local. |
| `MAIL_FROM` | El mismo correo remitente. |
| `APP_PUBLIC_URL` | `https://acapulco-indications.vercel.app`. |
| `INVITATION_LIFETIME` | `PT24H`. |

`APP_PUBLIC_URL` debe ser solo el origen: `https://acapulco-indications.vercel.app`.
No agregar `/login`, `/crear-contrasena`, parámetros ni una URL de localhost.

Vercel no recibe los archivos `.env` y `.env.prod`: los ignoran Git y la configuración
de despliegue. Cargar las variables en el panel de Vercel, sin comillas adicionales.
Para modificar variables de un proyecto creado, entrar en **Settings → Environment Variables**.
Los cambios solo afectan a nuevos despliegues; es necesario volver a desplegar.
[Documentación de variables de Vercel](https://vercel.com/docs/environment-variables/managing-environment-variables).

## 4. Desplegar y comprobar la API

1. Pulsar **Deploy** en el proyecto de la API.
2. Revisar el log de construcción del contenedor y los logs de ejecución.
3. El primer arranque aplica las migraciones Flyway a Neon y crea el superadmin si
   la base está vacía. No hay que crear las tablas manualmente.
4. Guardar el dominio estable de producción de la API.
5. Abrir en el navegador:

```text
https://tu-api.vercel.app/api/v1/analysis-types
```

Debe devolver una respuesta JSON paginada. Esta consulta también provoca el arranque
si la instancia todavía no estaba activa. Si hay un error de conexión, comprobar
`DB_URL`, credenciales y TLS en los logs.

Swagger está desactivado con el perfil `prod`; que `/swagger-ui/index.html` no abra
es el comportamiento previsto. Usar el endpoint público anterior para comprobar la API.

Comprobar también que el dominio de producción permite llamadas del servidor de la
web: una pantalla de Deployment Protection de Vercel no equivale a la autenticación
de la API y puede bloquear estas peticiones.

La base de Neon ya existe, pero el despliegue sí puede cambiar su esquema al aplicar
migraciones. Si contiene datos de negocio, revisar el historial Flyway y disponer de
un respaldo antes de ese arranque. No habilitar `ddl-auto=update` ni el baseline automático.

## 5. Conectar la web con la API

En el proyecto de la web, ir a **Settings → Environment Variables** y configurar para
**Production**:

```dotenv
BACKEND_API_URL=https://tu-api.vercel.app/api/v1
BACKEND_API_TIMEOUT_MS=30000
```

Reemplazar `tu-api.vercel.app` por el dominio real. Conservar `/api/v1` y no utilizar
el prefijo `NEXT_PUBLIC_`. No agregar las credenciales de Neon o Gmail al frontend.

Ir a **Deployments** y realizar un **Redeploy** de producción para aplicar las variables.
Después comprobar el catálogo y abrir el detalle de una prueba publicada.

## 6. Ingresar y cerrar la inicialización

1. Abrir `https://acapulco-indications.vercel.app/login`.
2. Ingresar con el correo y la contraseña del superadmin configurados en `.env.prod`.
3. Comprobar el acceso al dashboard y a Usuarios.
4. En el proyecto de la API, cambiar `BOOTSTRAP_ADMIN_ENABLED=false` y eliminar
   `ADMIN_PASSWORD` de las variables de Production.
5. Volver a desplegar la API y comprobar que el superadmin conserva su acceso.

Desactivar el bootstrap no borra el usuario ni cambia la contraseña almacenada en Neon.
Las credenciales compartidas en el chat deben sustituirse antes del uso real; cambiar
la contraseña del usuario existente requiere un flujo explícito, no modificar el bootstrap.

## 7. Probar las invitaciones

1. Desde Usuarios, crear una cuenta con un correo de prueba que puedas consultar.
2. Abrir el correo de ADARK Solutions y pulsar **Crear mi contraseña**.
3. Verificar que el enlace abre el dominio de producción de la web.
4. Elegir y confirmar la contraseña; luego iniciar sesión.
5. Comprobar que desaparece el estado **Contraseña pendiente**.

Si el correo no llega, revisar Spam y la configuración SMTP. Si el botón apunta a
localhost o a otro dominio, corregir `APP_PUBLIC_URL` y desplegar nuevamente la API
antes de reenviar una invitación.

## Problemas frecuentes

| Síntoma | Comprobación |
| --- | --- |
| Vercel intenta compilar Java como Node | Importar `acapulco-api` como Container y revisar `Dockerfile.vercel`. |
| La API no arranca | Revisar logs, perfil `prod`, puerto 8080 y conexión a Neon. |
| La web compila pero no muestra datos | Revisar `BACKEND_API_URL`, su `/api/v1` y el Redeploy del frontend. |
| La primera petición tarda | Puede requerir arrancar una instancia; la web usa un timeout de 30 segundos. |
| Cambié variables y no se aplican | Ejecutar un nuevo despliegue del proyecto afectado. |
| No puedo entrar con el superadmin | Comprobar que terminó la inicialización y que se utilizó la base prevista. |
| No llega la invitación | Revisar SMTP, contraseña de aplicación y correo remitente. |
| Neon contiene datos pero no tiene historial Flyway | Preparar una adopción controlada; no activar baseline a ciegas. |

Para detalles técnicos adicionales, consultar [PRODUCTION.md](PRODUCTION.md) y el
[README del backend](README.md).
