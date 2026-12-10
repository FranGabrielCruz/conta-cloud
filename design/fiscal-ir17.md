# Fiscal > IR-17

Pantalla de consulta de ancho completo. Encabezado con Historial, Vista previa
y Preparar (bloqueado). Acciones icon-only 40×40, icono 22×22, tooltip y aria-label.
Período MM/YYYY y Actualizar consulta. Una barra de estado con Eye y Settings
contextual cuando el dato pueda corregirse en Configuración fiscal.

Cuatro indicadores con desconocidos explícitos, cobertura explicada por fuente,
subtotales observados por universo/concepto/moneda y hechos con paginación de 10.
Eye directo y discreto en cada fila. Sin menú de tres puntos, CRUD o recaptura.
Retribuciones sin fuente aprobada se muestran como cobertura pendiente.

Reutiliza los componentes y estilos responsive de consulta fiscal existentes.
Indicadores 4/2/1 columnas y detalle 4/2/1. Los Grid permiten desplazamiento interno
cuando la información excede el ancho; sin forzar desbordamiento de la página.
Fechas DD/MM/YYYY y montos #,##0.00. Desconocidos nunca se presentan como cero.
Vista previa parcial en tabs IR-17, R9C pendiente y soportes informativos.
Cerrar al extremo derecho, Escape y foco de retorno mediante Dialog de Vaadin.
