# Raw Requirements
 
## RF38: Mantener un historial de los usuarios de la facultad
 
| Campo | Detalle |
|---|---|
| **Descripción** | El sistema debe ser capaz de mantener un historial de los usuarios de la facultad. |
| **Actor** | Administrador Global, Administrador de Unidad o Auditor |
| **Entrada** | Ingresa a Historial, selecciona Usuarios |
| **Condición** | El usuario debe estar autenticado en el sistema y contar con el rol de Administrador Global, Administrador de Unidad.
Si es Administrador de Unidad, sólo podrá visualizar los usuarios de su propia unidad
Los usuarios que aparecen en este historial son tanto usuarios “activos”, “de licencia” (este estado aplica a docentes solamente), o “dados de baja”  |
| **Salida** | Listado cronológico (por defecto, del más reciente al más antiguo) de los usuarios pertenecientes a la facultad, mostrando para cada registro: Apellido y Nombre, estado, Fecha de creación, Rol, nombre de cargo, último acceso al sistema. |