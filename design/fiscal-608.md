# Fiscal 608 — interfaz consolidada v3

- Cabecera: Historial, Vista previa y Generar. Acciones iconográficas MAIN; vista previa y generación tienen permisos separados.
- Tres filtros: Período, Tipo de anulación y Buscar. Distribución de tres/dos/una columnas.
- Cinco indicadores del período completo: Reportables, Excluidos, Pendientes de revisión, Validación y Estado 608. Información desconocida usa «—».
- Un estado operativo con causa concreta; acceso a incidencias, excluidos, pendientes y validación cuando corresponda. Configurar solo dirige a datos empresariales reales con permiso; no hay selector de versiones.
- Grid de cinco columnas: NCF, Fecha anulación, Tipo anulación, Origen y Ver comprobante. Acción Eye directa, sin menú, tooltip y nombre accesible. Diez registros por defecto; paginación en PostgreSQL para snapshots vigentes.
- Detalle de solo lectura con cuatro/dos/una columnas: información fiscal, origen/secuencia, reportabilidad y observación. Ambas fechas y período se distinguen expresamente.
- Vista previa del snapshot completo con versión y corte, paginación independiente y clasificación explícita; no se presenta como TXT certificado.
- Cerrar es iconográfico, gris y a la derecha. No se crean controles Presentar, Aceptar, Rectificar ni alta manual de anulaciones.

Las exclusiones no se pintan automáticamente como errores. Una página vacía con fuentes pendientes muestra revisión, sin sugerir cero actividad.

Resumen, mensajes, Grid y paginación ocupan el 100 % del ancho útil, sin límite
máximo heredado de los filtros. Las columnas se ajustan al contenido y distribuyen
el espacio restante. Configurar datos fiscales lleva a `/configuracion-fiscal`
con reporte y período; solo aparece ante datos empresariales faltantes y permiso
de edición. Guardar vuelve al mismo período y recalcula el contexto. No se ofrece
el ojo de incidencias cuando no existen incidencias reales.
