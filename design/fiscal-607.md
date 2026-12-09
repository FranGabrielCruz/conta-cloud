# Referencia 607

Referencia funcional y visual suministrada por el usuario: «ESPECIFICACIÓN FUNCIONAL, VISUAL Y TÉCNICA CONTACLOUD — FISCAL > 607 VENTAS DE BIENES Y SERVICIOS», versión revisada (124 secciones).

- Encabezado con Historial, Vista previa y Generar, en ese orden: acciones iconográficas de 40×40 e iconos 22×22; no Nuevo ni impresora.
- Filtros período, comprobante, ingreso y búsqueda: cuatro columnas en escritorio, dos en tablet y una en móvil.
- Resumen fiscal del período completo, resumen de consumo independiente a ancho completo, detalle individual paginado, estado e incidencias.
- Grid con RNC/Cédula, cliente, NCF, fecha, tipo de ingreso, monto, ITBIS y únicamente Ver en acciones.
- Detalle de solo lectura por secciones; cuatro/dos/una columnas. Cierre gris a la derecha. Trazabilidad de origen y fiscal, monedas y conversión histórica visibles.
- No confundir filtros de consulta con alcance de la declaración, resumen de consumo con RFCE o generación con presentación.

## Simplificación visual revisada — 08/12/2026

- Cinco indicadores permanentes: Registros, Ventas, Monto neto, ITBIS y Retenciones. La retención posterior aparece como contexto únicamente cuando su cantidad es mayor que cero.
- Un único estado operativo dentro del resumen. Precedencia: errores bloqueantes, revisión de aplicabilidad, información desactualizada, advertencias, ausencia confirmada de operaciones y validación correcta. No aplicabilidad se expresa en lenguaje funcional.
- Versiones, hashes y estados técnicos quedan en historial, vista previa o detalle; no aparecen como etiquetas permanentes en la pantalla principal.
- Sin tarjeta de validación vacía, texto permanente sobre filtros ni advertencia de presentación al pie. Esta última se conserva en la confirmación de generación.
- Vacíos diferenciados: período sin registros frente a filtros sin coincidencias. El resumen y las salidas oficiales conservan su alcance global.
- Validar se ofrece dentro del estado cuando hace falta; Configurar aparece en el contexto de revisión y sigue disponible desde el historial para usuarios autorizados.

Implementación: Fiscal607View, Fiscal607ConfiguracionView, ClasificacionFiscalVentaView y estilos `.cc-607-*` del tema compartido. Evidencia técnica y límites de verificación en `docs/fiscal-607.md`.

## Contexto fiscal automático — 09/12/2026

- Sin formulario de aplicabilidad histórica ni selección de versiones técnicas. El antiguo acceso de configuración sirve exclusivamente para clasificar impuestos.
- La causa de un contexto pendiente tiene prioridad sobre cifras y errores derivados. Los cinco indicadores muestran «—» y la vista previa queda deshabilitada hasta resolver el contexto.
- Los datos empresariales faltantes se identifican por su nombre. La acción «Configurar datos fiscales» es iconográfica y utiliza el componente MAIN de 40×40, icono de 22×22, tooltip y nombre accesible. Solo aparece con destino real autorizado.
- La edición de hechos fiscales pertenece a Datos de empresa, con vigencia y referencia. No representa una selección de aplicabilidad del reporte.
- Los problemas internos de reglas o formatos muestran un mensaje funcional, sin acción ficticia de configuración. Las incidencias contabilizan el problema en lugar de mostrar cero junto a una advertencia.
- Se mantienen Historial, Vista previa y Generar en la cabecera; los estados técnicos y versiones permanecen en la trazabilidad.
