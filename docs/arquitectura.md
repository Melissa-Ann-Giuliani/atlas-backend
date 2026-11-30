# Arquitectura y Seguridad — ATLAS Backend

Este documento describe cómo está organizado el código de `atlas-backend`, qué convenciones de capas y DTOs sigue el proyecto, y cómo funcionan la autenticación JWT y los permisos por rol.

---

## 1. Estilo arquitectónico y flujo de una petición

ATLAS utiliza una **arquitectura en capas** (*Layered Architecture*) organizada **por módulo de dominio** (*package-by-feature*) dentro de `src/main/java/com/atlas/atlas_backend/`.

```mermaid
flowchart LR
    FE["Frontend / Cliente"] -->|"HTTP + Bearer JWT"| SEC["SecurityConfig + JwtAuthenticationFilter"]
    SEC -->|"Request / Params"| CTRL["Controller (@RestController)"]
    CTRL -->|"Invoca lógica"| SVC["Service (@Service)"]
    SVC -->|"Consulta / Persiste"| REPO["Repository (@Repository)"]
    REPO <-->|"JPA / Hibernate"| DB[("PostgreSQL (ATLAS)")]
    SVC -->|"Audita cambios"| CAMBIO["CambioService"]
    SVC -->|"Notifica async"| MAIL["EmailService"]
    SVC -->|"Response / DTO"| CTRL
    CTRL -->|"JSON / PDF / XLSX"| FE
```

---

## 2. Convenciones de clases por capa

Dentro de cada módulo de dominio se repiten las mismas piezas:

| Capa / Sufijo | Rol | Por qué se usa en ATLAS |
| :--- | :--- | :--- |
| **Entity** (`Cargo`, `Docente`, etc.) | Mapea una tabla de PostgreSQL con `@Entity` y `@Table`. | Representa el modelo persistente. No se expone directamente en endpoints complejos para evitar fugas de datos internos, ciclos JSON o `LazyInitializationException`. |
| **Repository** (`*Repository`) | Interfaz que extiende `JpaRepository<T, ID>` (y opcionalmente `JpaSpecificationExecutor`). | Encapsula el acceso a BD, consultas JPQL (`@Query`) y filtros dinámicos (`CambioSpecification`). |
| **Service** (`*Service`) | Anotado con `@Service` y `@Transactional`. | Concentra reglas de negocio, validaciones de permisos por unidad académica, transiciones de estado, auditoría en `CambioService` y disparo de emails. |
| **Controller** (`*Controller`) | Anotado con `@RestController` y `@RequestMapping("/api/...")`. | Define rutas HTTP, valida entrada (`@Valid`), controla roles con `@PreAuthorize` y traduce excepciones a códigos HTTP (`ErrorResponse`). |
| **Request** (`*Request`, `*CreateRequest`, `*UpdateRequest`, `*PatchRequest`) | DTO de entrada (body JSON). | Desacopla el contrato HTTP de la entidad y aplica validaciones con Jakarta Validation (`@NotNull`, `@NotBlank`, etc.). |
| **Response / DTO** (`*Response`, `*DetailDTO`, `*ListDTO`) | DTO de salida. | Controla exactamente qué campos recibe el frontend. En listados paginados (`*ListDTO`) se suelen usar **proyecciones por interfaz de Spring Data JPA** para traer solo las columnas necesarias en SQL. |

---

## 3. Mapa de módulos y rutas base

| Módulo | Ruta base | Responsabilidad |
| :--- | :--- | :--- |
| `auth` | `/api/auth` | Login, registro, renovación de JWT, recuperación y cambio de contraseña. |
| `security` | — | `SecurityConfig`, filtro `JwtAuthenticationFilter`, `JwtUtil`, `CustomUserDetailsService` y bloqueo por intentos fallidos (`LoginAttemptService`). |
| `config` | — | Configuración transversal (por ejemplo, `OpenApiConfig` para Swagger/OpenAPI). |
| `usuario` | `/api/usuarios`, `/api/docentes`, `/api/roles` | Gestión de usuarios (`AdminGlobal`, `AdminUnidad`, `Auditor`, `Docente`), perfil propio (`/me`), cargos/funciones de docentes y exportación. |
| `unidad` | `/api/unidades`, `/api/tipos-unidad` | Unidades académicas (Centros, Departamentos, Institutos) y sus tipos. |
| `materia` | `/api/materias` | Alta, edición, baja lógica y consulta de materias por unidad. |
| `catedra` | `/api/catedras` | Gestión de cátedras asociadas a materias y docentes directores. |
| `cargo` | `/api/cargos` | Alta, edición, subdivisión en subcargos, baja lógica, asignación de funciones y exportación. |
| `designacion` | `/api/designaciones` | Registro de designaciones, vinculación con cargos, redesignaciones y gestión/resumen de vencimientos. |
| `funcion` | *(vía `/api/cargos/{cargoId}/funciones`)* | Asignación de funciones docentes (horas/materias) dentro de un cargo. |
| `licencia` | `/api/licencias`, `/api/motivos-licencias` | Consulta, detalle, exportación y sincronización automática de vencimiento de licencias (`LicenciaExpirationService`). |
| `renuncia` | *(capa de dominio/servicio)* | Entidades y servicios de renuncias y motivos de renuncia. |
| `subrogancia` | *(capa de dominio/servicio)* | Entidades y servicios de subrogancias de cargos. |
| `dashboard` | `/api/inicio` | Estadísticas consolidadas del mapa docente (`/api/inicio/mapa-docente`). |
| `cambio` | `/api/cambios` | Historial y auditoría de operaciones (`ALTA`, `MODIFICACION`, `BAJA`) con filtros dinámicos y exportación. |
| `archivo` | `/api/archivos` | Subida, listado por trámite y descarga segura de adjuntos (guardados en `uploads/`). |
| `export` | *(usado desde controllers)* | Generación centralizada de archivos **PDF** (`OpenPDF`) y **Excel** (`Apache POI`) para listados y auditoría. |
| `notification` | — | Envío asíncrono de correos electrónicos (`EmailService`). |
| `caracter`, `categoria`, `dedicacion`, `origen` | `/api/caracteres`, `/api/categorias`, `/api/dedicaciones`, `/api/origenes` | Catálogos maestros del sistema. |
| `error` | — | Estructura estándar de respuestas de error (`ErrorResponse`). |

---

## 4. Seguridad y autenticación JWT

### Flujo de autenticación
1. El cliente envía credenciales a `POST /api/auth/login`.
2. `LoginAttemptService` bloquea temporalmente por **1 minuto** tras **5 intentos fallidos** consecutivos.
3. Si las credenciales son válidas, `JwtUtil` firma un token HMAC-SHA con vigencia de **60 minutos** que incluye:
   - `sub`: `username`
   - `role`: rol normalizado (`ROLE_ADMIN_GLOBAL`, `ROLE_ADMIN_UNIDAD`, `ROLE_AUDITOR`, `ROLE_DOCENTE`)
   - `tokenVersion`: versión actual del token del usuario en BD (`usuario_token_version`)
4. En cada petición protegida, `JwtAuthenticationFilter` valida firma, expiración, estado activo del usuario y coincidencia de `tokenVersion`. Al cambiar contraseña o dar de baja un usuario, `tokenVersion` se incrementa e invalida inmediatamente los tokens anteriores.
5. Las sesiones son **stateless** (`SessionCreationPolicy.STATELESS`), con CORS habilitado para `http://localhost:5173` en desarrollo local (en producción el frontend hace proxy de `/api/` bajo el mismo dominio).

### Endpoints públicos vs. protegidos (`SecurityConfig`)
- **Públicos (`permitAll`)**:
  - Autenticación: `/api/auth/login`, `/api/auth/register`, `/api/auth/reset-password`, `/api/auth/renew`
  - Catálogos: `/api/caracteres`, `/api/categorias`, `/api/dedicaciones`, `/api/tipos-unidad`, `/api/unidades`, `/api/motivos-licencias`, `/api/origenes`
  - Documentación API: `/v3/api-docs/**`, `/swagger-ui/**`, `/swagger-ui.html`
- **Protegidos (`authenticated` + `@PreAuthorize`)**:
  - Todo el resto de `/api/**`, incluyendo `/api/archivos/**` y `/api/auth/change-password`.

---

## 5. Matriz de roles y permisos

`CustomUserDetailsService` normaliza los nombres de roles de la base de datos a autoridades de Spring Security:

| Rol en BD | Autoridad Spring | Alcance de datos |
| :--- | :--- | :--- |
| `Administrador Global` | `ROLE_ADMIN_GLOBAL` | Acceso total a todas las unidades académicas. |
| `Administrador de Unidad` | `ROLE_ADMIN_UNIDAD` | Acceso restringido a los datos de su propia `unidad_id` (validado en la capa `*Service`). |
| `Auditor` | `ROLE_AUDITOR` | Solo lectura y exportación global (sin permisos de creación, edición ni baja). |
| `Docente` | `ROLE_DOCENTE` | Consulta de su propio perfil (`/api/usuarios/me`, `/api/docentes/{id}`) y cambio de contraseña. |

### Permisos por funcionalidad

| Funcionalidad / Recurso | Admin Global | Admin de Unidad | Auditor | Docente |
| :--- | :---: | :---: | :---: | :---: |
| Perfil propio (`/api/usuarios/me`) y cambio de contraseña | Sí | Sí | Sí | Sí |
| Dashboard mapa docente (`/api/inicio/mapa-docente`) | Global | Su unidad | Global | No |
| Listado y exportación de docentes, cargos, licencias, vencimientos, usuarios y auditoría | Global | Su unidad | Global | No |
| Detalle de docente (`/api/docentes/{id}`) | Todos | Su unidad | Todos | Solo propio |
| Alta/edición de docentes, cargos, designaciones, funciones, materias y cátedras | Global | Su unidad | No | No |
| Subdividir cargos (`/api/cargos/subdividir`) y redesignar (`/api/designaciones/{id}/redesignar`) | Global | Su unidad | No | No |
| Baja de cargo (`/api/cargos/{id}/baja`) | Sí | No | No | No |
| Alta/edición/baja de Admin Global, Admin de Unidad y Auditor (`/api/usuarios/...`) | Sí | Solo editar su perfil (`admin-unidad/{id}`) | No | No |
| Resetear contraseña de otro usuario (`POST /api/usuarios/{id}/reset-password`) | Sí | No | No | No |
| Subir y descargar archivos adjuntos (`/api/archivos/**`) | Sí | Sí | Sí | Sí (autenticado) |
