# Reglas del backend

## Cuenta ADMIN para pruebas locales

- El arranque puede crear una cuenta de laboratorio con rol `ADMIN` mediante
  `BOOTSTRAP_LAB_ADMIN_ENABLED=true`, `LAB_ADMIN_EMAIL` y `LAB_ADMIN_PASSWORD`.
  Esta creación está desactivada por defecto y debe permanecer desactivada en producción.
- Guardar las credenciales de prueba exclusivamente en el `.env` local ignorado por
  Git. No añadir cuentas de prueba ni contraseñas a migraciones, código o archivos
  de configuración de producción.
- La cuenta debe poder crearse aunque ya exista el superadmin. Al reiniciar, conservar
  contraseñas, estado, roles y permisos existentes; no duplicar cuentas ni elevar
  privilegios de otra cuenta que ya use el correo configurado.

## Identidad de catálogos y contratos

- Las relaciones, selecciones y filtros deben usar el `id` o el `code` estable del
  contrato. Los nombres, descripciones, etiquetas traducidas y posiciones de un select
  no son identificadores de negocio.
- Las categorías se referencian mediante `analysisTypeId`, las muestras mediante
  `sampleTypeIds` y los estados mediante sus códigos (`DRAFT`, `PUBLISHED`). No aceptar
  textos como `Hematología`, `Suero`, `Borrador` o `Publicada` en lugar de esos valores.
- Mantener tipos explícitos en DTOs y validar IDs, existencia de los registros y
  relaciones antes de persistir. Una selección inválida no debe producir cambios
  parciales. Documentar la diferencia entre omitir una colección y enviar `[]`.
- Los IDs generados pueden variar entre entornos. No fijar IDs de categorías o
  muestras en servicios, controladores o contratos a partir del orden de las semillas.
  Si se necesita una identidad común entre entornos, incorporar un código estable
  explícito al modelo y al contrato mediante una migración; no deducirlo del nombre.

## Datos y presentación

- La base de datos y la API contienen datos del dominio y sus relaciones. Los
  catálogos exponen `id`, `name` y `description`; las categorías principales también
  exponen un `code` de dominio estable y de solo lectura. Los códigos no son metadatos visuales.
- Los iconos, colores, clases CSS, variantes visuales y traducciones pertenecen al
  frontend. No añadir columnas, campos de entidad, DTOs ni semillas para guardarlos.
- Una modificación visual o de etiqueta no debe cambiar los identificadores ni las
  relaciones existentes. Mantener los contratos independientes de librerías de UI.

## Migraciones y datos iniciales

- Flyway gestiona el esquema y los datos iniciales; Hibernate debe validar el modelo
  con `ddl-auto=validate`. Crear migraciones versionadas en
  `src/main/resources/db/migration` para los cambios de estructura o datos.
- No editar ni renumerar migraciones ya aplicadas en un entorno compartido o
  desplegado. Los cambios posteriores deben usar una nueva versión.
- Las semillas deben conservar IDs, datos y relaciones existentes, y evitar insertar
  duplicados. Se permite normalizar nombres para reconocer registros históricos
  durante la adopción de datos; esto no convierte esos nombres en identificadores
  para la API ni para las selecciones del frontend.
- No asignar categorías o muestras a pruebas por suposición. Cargar los catálogos
  por separado y guardar las asociaciones con sus claves foráneas reales.
- Verificar las migraciones en bases aisladas, incluyendo una base vacía y otra con
  datos existentes. No aplicar migraciones a una base de negocio sin autorización
  para ese entorno. La autorización previa y explícita del usuario sigue vigente.
