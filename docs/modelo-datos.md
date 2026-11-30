# Modelo de Datos — ATLAS Backend

Este documento resume las tablas principales de la base de datos PostgreSQL (`ATLAS`), sus relaciones y el flujo de trabajo obligatorio debido a la configuración `ddl-auto=validate`.

---

## 1. Diagrama Entidad-Relación (principales entidades)

```mermaid
erDiagram
    ROLES ||--o{ USUARIOS : "asigna rol"
    ROLES ||--o{ ROLES_PERMISOS : "tiene"
    PERMISOS ||--o{ ROLES_PERMISOS : "pertenece"

    USUARIOS ||--o| DOCENTES : "es"
    USUARIOS ||--o| ADMIN_GLOBALES : "es"
    USUARIOS ||--o| ADMIN_DE_UNIDAD : "es"
    USUARIOS ||--o| AUDITORES : "es"
    USUARIOS ||--o{ TELEFONOS_USUARIOS : "tiene"
    DOCENTES ||--o{ TELEFONOS_DOCENTES : "tiene"

    TIPO_DE_UNIDAD ||--o{ UNIDADES : "clasifica"
    UNIDADES ||--o{ ADMIN_DE_UNIDAD : "administra"
    UNIDADES ||--o{ MATERIAS : "ofrece"
    UNIDADES ||--o{ CARGOS : "posee"

    MATERIAS ||--o{ CATEDRAS : "agrupa"
    DOCENTES ||--o{ CATEDRAS : "dirige"

    DOCENTES ||--o{ DESIGNACIONES : "recibe"
    DESIGNACIONES ||--o{ CARGOS : "vincula"
    CARGOS ||--o{ CARGOS : "predecesor / division"
    CARGOS ||--o{ FUNCIONES : "asigna"
    MATERIAS ||--o{ FUNCIONES : "corresponde"
    CARGOS ||--o{ SUBROGANCIAS : "cubre"

    ORIGEN ||--o{ CARGOS : "origen"
    CARACTERES ||--o{ CARGOS : "caracter"
    CATEGORIAS ||--o{ CARGOS : "categoria"
    DEDICACIONES ||--o{ CARGOS : "dedicacion"

    DESIGNACIONES ||--o{ LICENCIAS : "suspende"
    MOTIVOS_LICENCIAS ||--o{ LICENCIAS : "motiva"

    DESIGNACIONES ||--o{ RENUNCIAS : "finaliza"
    MOTIVOS_RENUNCIAS ||--o{ RENUNCIAS : "motiva"

    USUARIOS ||--o{ CAMBIOS : "realiza / afectado"
    UNIDADES ||--o{ CAMBIOS : "contexto"
```

> **Nota sobre `archivos`:** La tabla `archivos` utiliza una referencia polimórfica mediante `archivo_tipo_tramite` (por ejemplo, `DESIGNACION`, `LICENCIA`) y `archivo_tramite_id`, sin foreign key directa a una única tabla. El archivo físico se almacena en el directorio configurado en `file.upload-dir` (por defecto `uploads/`) con `archivo_nombre_encriptado` (único).

---

## 2. Agrupación de tablas

### Usuarios, roles y perfiles (herencia de tabla por subtipo)
- `usuarios`: datos base de acceso (`usuario_username`, `usuario_contrasenia` con BCrypt, `usuario_activo`, `usuario_debe_cambiar_contrasenia`, `usuario_fecha_reset`, `usuario_token_version`, `rol_id`).
- `docentes`, `admin_globales`, `admin_de_unidad`, `auditores`: comparten `usuario_id` como PK y FK a `usuarios`.
- `roles`, `permisos`, `roles_permisos`: catálogo de roles y permisos.
- `telefonos_usuarios`, `telefonos_docentes`: teléfonos asociados.

### Estructura académica y catálogos
- `tipo_de_unidad` (`Centro`, `Departamento`, `Instituto`) y `unidades`.
- `materias` y `catedras` (vinculadas a una materia y a un `docente` director).
- Catálogos de cargos: `origen`, `caracteres`, `categorias`, `dedicaciones` (incluye `dedicacion_horas`).

### Trámites y mapa docente
- `cargos`: unidad presupuestaria/académica con `cargo_codigo`, `cargo_horas_ocupadas`, `cargo_estado` (`Libre`, `Asignado`, `Licencia`, `Dado de baja`), autorreferencias `cargo_predecesor_id` y `cargo_origen_division`, y relación opcional `designacion_id`.
- `designaciones`: resolución (`designacion_numero_resolucion`), vigencia (`designacion_fecha_inicio`, `designacion_fecha_fin`) y estado (`Activo` / `Activa`, `Licencia`, `Renovada`, etc.) asociadas a un `docente`.
- `funciones`: distribución horaria (`funcion_horas`, `funcion_tipo`, `funcion_nombre`) vinculando un `cargo` con una `materia`.
- `licencias` y `motivos_licencias`: fechas reales/estimadas (`licencia_fecha_inicio`, `licencia_fecha_fin`, `licencia_fecha_fin_estim`) y cantidad de días.
- `renuncias` y `motivos_renuncias`: registro de bajas por renuncia sobre una designación.
- `subrogancias`: cobertura temporal sobre un `cargo`.

### Auditoría y adjuntos
- `cambios`: bitácora de auditoría con índices en `cambio_fecha_hora DESC`, `unidad_id` y `usuario_afectado_id`.
- `archivos`: metadatos de documentación adjunta a trámites.

---

## 3. Regla crítica: `ddl-auto=validate` y cambios de esquema

En `src/main/resources/application.properties` está configurado:

```properties
spring.jpa.hibernate.ddl-auto=validate
```

Esto significa que **Hibernate NO crea ni modifica tablas automáticamente en PostgreSQL**; solo valida al arrancar que todas las entidades `@Entity` y sus columnas coincidan con el esquema existente. Si falta una columna o cambia un tipo de dato, la aplicación **fallará al iniciar**.

### Flujo recomendado al modificar entidades o columnas
1. **Actualizar la entidad Java** (`@Entity`, `@Column`, etc.).
2. **Actualizar [`init-atlas-db.sql`](../init-atlas-db.sql)** para que las instalaciones nuevas (y el volumen inicial de Docker) nazcan con el esquema actualizado.
3. **Aplicar el `ALTER TABLE` manualmente** en tu PostgreSQL local (y en el servidor de producción, ya que Docker solo ejecuta `init-atlas-db.sql` cuando el volumen de datos está vacío).
4. **Correr `./mvnw test`**: los tests usan H2 con `ddl-auto=create-drop`, lo que valida el mapeo JPA en memoria; luego arrancá la app contra PostgreSQL para confirmar que `ddl-auto=validate` pasa sin errores.
