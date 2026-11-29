# Fiscal > 608: comprobantes anulados

El reporte consulta anulaciones originadas en NCF y Facturación; no ofrece altas ni edición manual. Conserva motivo oficial, nombre histórico, fechas, NCF, documento, actor y TraceId. La anulación del origen y el hecho fiscal se confirman en la misma transacción. No disminuye la secuencia ni permite reutilizar un NCF.

Versión `DGII-608-2018-05`, [Norma 07-2018, Anexo C](https://dgii.gov.do/legislacion/normasGenerales/Documents/NG%20sobre%20Comprobantes%20Fiscales/Norma07-18.pdf). Se utiliza la fecha de **anulación**, como indica la definición normativa del campo y la especificación del producto. No se sustituye por la fecha de emisión aunque exista texto ambiguo en instructivos complementarios.

El registro individual conserva únicamente números efectivamente asignados desde esta implementación. No se reconstruyen números emitidos a partir del contador histórico de una secuencia. En NCF, el detalle de un rango permite consultar los números asignados y abrir el detalle individual para anularlos.

En Facturación se puede seleccionar explícitamente un tipo tradicional con rango vigente. Su NCF se asigna al confirmar y se conserva en el registro y el documento PDF. La emisión electrónica activa conserva su circuito propio y evita asignar simultáneamente un NCF tradicional.

La anulación directa de facturas está limitada a operaciones admitidas: sin cobros, inventario, notas activas ni aplicaciones que requieran reversión formal. Las operaciones con efectos adicionales requieren su flujo operativo de devolución/corrección; no se crea una nota de crédito automáticamente para simular la anulación.

Los e-CF se excluyen del formato tradicional y mantienen su proceso electrónico. No se declara una anulación DGII exitosa sin ambiente/certificado y respuesta efectiva.

La tabla tiene diez registros por defecto y una única acción Ver. Resumen, validación y TXT utilizan todo el período, independientemente de filtros secundarios y paginación. Las generaciones conservan archivo inmutable, hash, fuente, actor y TraceId; generar no equivale a presentar. El reporte requiere `fiscal_608.ver` o `fiscal_608.generar` según operación, y la anulación exige el permiso específico del origen.
