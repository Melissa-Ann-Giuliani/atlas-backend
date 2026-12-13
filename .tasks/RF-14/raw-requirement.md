# Raw Requirements
 
## RF14: Mantener la cantidad de días restantes de licencia del docente 
 
| Campo | Detalle |
|---|---|
| **Descripción** | El sistema debe ser capaz de mantener la cantidad de días restantes de licencia del docente |
| **Actor** | Docente, Administrador Global o Administrador de Unidad |
| **Entrada** | En el caso del docente, puede ver en su Perfil la cantidad de días restantes de su licencia
En el caso de los administradores, al ingresar a Listado, luego Licencias, podrá ingresar a ver en cualquier licencia activa, la cantidad de días restantes de la licencia y el docente ligado a ella |
| **Condición** | Los días asignados corresponden al cupo definido por motivo en `motivos_licencias` (`motivo_l_dias_corresp`) dentro del ciclo lectivo vigente (1 de abril al 31 de marzo)
Se descuentan automáticamente los días ya utilizados en licencias en estado `APROBADA` dentro del período vigente (prorrateando los días que correspondan al período) |
| **Salida** | Se muestra la cantidad de días de licencia restantes del período en curso. |