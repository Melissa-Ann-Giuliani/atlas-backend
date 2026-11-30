# ATLAS — Sistema de Gestión de Mapa Docente (FFHA)

Servicio backend de **ATLAS**, orientado a automatizar la gestión de trámites docentes de la Facultad de Filosofía, Humanidades y Artes (designaciones, cargos, funciones, licencias, renuncias, subrogancias), administrar la estructura académica, auditar operaciones y proveer estadísticas e informes exportables.

## Tecnologías

- **Java 17** y **Spring Boot 3.3** (Web, Data JPA, Security, Validation, Mail)
- **PostgreSQL** (producción y desarrollo local) / **H2** (tests)
- **Autenticación JWT** (`jjwt 0.12.5`)
- **Exportación de reportes**: Apache POI (Excel `.xlsx`) y OpenPDF (`.pdf`)
- **Documentación OpenAPI / Swagger**: `springdoc-openapi`
- **Maven** (incluye Maven Wrapper `./mvnw`)

## Requisitos previos

- **JDK 17**
- **PostgreSQL** corriendo localmente (puerto por defecto `5432`)
- **Git** (no necesitás instalar Maven globalmente; podés usar `./mvnw` o `mvnw.cmd`)

## Cómo empezar (entorno local)

### 1. Inicializar la base de datos

Crea la base de datos `ATLAS` en PostgreSQL y ejecuta el script [`init-atlas-db.sql`](init-atlas-db.sql), que genera el esquema completo y carga datos iniciales (catálogos, unidades académicas y usuarios de prueba):

```bash
psql -U postgres -c "CREATE DATABASE \"ATLAS\";"
psql -U postgres -d ATLAS -f init-atlas-db.sql
```

> **Importante:** El backend usa `spring.jpa.hibernate.ddl-auto=validate`, por lo que las tablas deben existir previamente en PostgreSQL y coincidir con las entidades JPA.

### 2. Configurar credenciales locales

Crea el archivo `src/main/resources/application-local.properties` (ignorado por Git) con tu contraseña de PostgreSQL y cualquier override local:

```properties
spring.datasource.password=tu_password_postgres
```

También puedes pasar la configuración mediante variables de entorno (ver tabla abajo).

### 3. Levantar el servidor

```bash
# Linux / macOS / Git Bash
./mvnw spring-boot:run

# Windows (PowerShell / CMD)
.\mvnw.cmd spring-boot:run
```

La API quedará disponible en `http://localhost:8081`.

## Variables de entorno y configuración

| Variable / Propiedad | Valor por defecto | Descripción |
| :--- | :--- | :--- |
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://localhost:5432/ATLAS` | URL JDBC de PostgreSQL |
| `SPRING_DATASOURCE_USERNAME` | `postgres` | Usuario de base de datos |
| `SPRING_DATASOURCE_PASSWORD` | *(vacío)* | Contraseña de base de datos |
| `JWT_SECRET` (`jwt.secret`) | *(clave por defecto solo para dev)* | Secreto HMAC para firmar/validar tokens JWT (obligatorio en producción) |
| `SPRING_MAIL_HOST` | `localhost` | Servidor SMTP para notificaciones por correo |
| `SPRING_MAIL_PORT` | `1025` | Puerto SMTP |
| `SPRING_MAIL_USERNAME` | `user` | Usuario SMTP |
| `SPRING_MAIL_PASSWORD` | `pass` | Contraseña SMTP |
| `file.upload-dir` | `uploads` | Carpeta local donde se guardan los archivos adjuntos (máx. 10 MB) |
| `atlas.licencias.sync-on-startup` | `true` | Sincroniza licencias vencidas al iniciar la aplicación |
| `atlas.licencias.expiration-cron` | `0 5 0 * * *` | Expresión cron para el job diario de vencimiento de licencias (00:05) |

## Documentación interactiva de la API (Swagger / OpenAPI)

Con el servidor levantado, puedes explorar y probar todos los endpoints desde:

- **Swagger UI:** `http://localhost:8081/swagger-ui.html`
- **Especificación OpenAPI (JSON):** `http://localhost:8081/v3/api-docs`

Para probar endpoints protegidos desde Swagger UI:
1. Ejecutá `POST /api/auth/login` con un usuario válido y copia el campo `token` de la respuesta.
2. Hacé clic en el botón **Authorize** (arriba a la derecha), pega el token (sin el prefijo `Bearer `) y confirmá.

## Tests

Los tests unitarios y de integración corren contra una base de datos **H2 en memoria** configurada en [`src/test/resources/application-test.properties`](src/test/resources/application-test.properties), por lo que no requieren PostgreSQL levantado:

```bash
./mvnw test
```

En Windows:

```powershell
.\mvnw.cmd test
```

## Documentación del proyecto

- [Arquitectura, capas y seguridad (`docs/arquitectura.md`)](docs/arquitectura.md)
- [Modelo de datos y flujo de esquema (`docs/modelo-datos.md`)](docs/modelo-datos.md)
- [Reglas de negocio, auditoría y notificaciones (`docs/reglas-de-negocio.md`)](docs/reglas-de-negocio.md)
- [Guía de despliegue y operación (`deploy/README.md`)](deploy/README.md)
