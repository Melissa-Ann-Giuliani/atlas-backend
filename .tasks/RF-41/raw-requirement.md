# Raw Requirements

## RF41: Notificar que algún dato específico perteneciente al docente debe ser modificado para corregirlo

| Campo | Detalle |
|---|---|
| **Descripción** | El sistema debe permitir notificar que algún dato específico perteneciente al docente debe ser modificado para corregirlo. |
| **Actor** | Auditor o Docente |
| **Entrada** | El usuario accede a los datos del docente (el Auditor desde Listado; el Docente desde su propio Perfil) y selecciona un botón para notificar el error, indicando específicamente cuál dato es el erróneo |
| **Condición** | El usuario debe estar autenticado y activo
Si es Docente, solo puede notificar errores sobre su propia información
Si es Auditor, puede notificar sobre cualquier docente dentro de su alcance
Debe seleccionarse un campo válido existente para poder notificar el error. |
| **Salida** | Se envía un mensaje de alerta a sus administradores de unidad correspondientes y a los administradores globales para su pronta corrección. |
