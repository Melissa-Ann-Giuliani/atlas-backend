# Raw Requirements
 
## RF13: Gestionar las licencias solicitadas por los docentes
 
| Campo | Detalle |
|---|---|
| **Descripción** | El sistema debe ser capaz de gestionar las posibles licencias solicitadas por los docentes |
| **Actor** | Administrador Global o Administrador de Unidad |
| **Entrada** | El administrador ingresa a Trámites, selecciona Licencias 
El administrador verá una lista de solicitudes de licencias pendientes, selecciona una de ellas, presionando sobre el botón “Revisar”
Al ingresar a la solicitud, verá los datos pertinentes:
N° de Legajo
N° de Resolución
Apellido y Nombre del docente solicitante
Departamento/Centro/Instituto perteneciente
Categoría
Dedicación
Caracter
Motivo de Licencia (por enfermedad, por estudio, por maternidad/paternidad)
Fecha de comienzo
Cantidad de Días
Fecha de Finalización
Observaciones o comentarios
Archivos adjuntos (si es que el docente ha adjuntado documentación) |
| **Condición** | El docente debe estar registrado y contar con una designación/cargo vigente
El tipo de licencia debe corresponder a uno de los motivos válidos y parametrizados en el sistema 
No debe existir superposición con otra licencia vigente del mismo docente  |
| **Salida** | Si aprueba la licencia, queda registrado en el sistema la licencia del docente, generando la documentación adecuada, vinculándola al docente, y dando la posibilidad de imprimir dicha documentación. El estado del docente se actualiza automáticamente, quedando en el sistema con el nuevo estado “Licencia” y se manda una notificación al docente solicitante. 
Si se rechaza, se notifica al docente. |