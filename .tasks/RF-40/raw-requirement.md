# Raw Requirements

## RF40: Mantener un registro histórico de los distintos tipos de trámites

| Campo | Detalle |
|---|---|
| **Descripción** | El sistema debe ser capaz de mantener un registro histórico de los distintos tipos de trámites correspondiente a cada docente de la facultad. |
| **Actor** | Administrador Global, Administrador de Unidad o Auditor |
| **Entrada** | Ingresa a Historial, selecciona Trámites |
| **Condición** | El usuario debe estar autenticado con alguno de los roles habilitados
El Administrador de Unidad solo puede consultar trámites de docentes de su propia unidad
Puede seleccionar filtros opcionales: tipo de trámite (licencia, designación, subrogación, modificación de datos, etc), rangos de fechas, entre otros. |
| **Salida** | Listado cronológico de trámites de docentes, indicando tipo de trámite, fecha, estado y usuario responsable. Si no hay coincidencias, se muestra un mensaje indicandolo. |
