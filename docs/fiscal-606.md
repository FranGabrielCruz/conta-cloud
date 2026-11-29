# Fiscal > 606

El reporte es una proyección de operaciones confirmadas, sin altas ni edición de filas fiscales. La ruta `fiscal/606` sustituye el placeholder. El listado tiene período MM/YYYY, estado de validación, proveedor con búsqueda paginada, búsqueda textual, resumen y paginación de diez filas. Las incidencias se consultan con el filtro Estado y el detalle Eye de cada documento. Los filtros del listado nunca recortan el archivo del período.

El resumen utiliza todas las operaciones del período, aunque la búsqueda, el proveedor, el estado o la página reduzcan las filas visibles. Sus seis indicadores ocupan el ancho disponible y el estado de preparación/generación se presenta por separado. La validación usa una barra compacta; Ver incidencias consulta las incidencias de todo el período en páginas de diez. El botón Vista previa muestra el TXT completo validado sin guardar una generación. El historial conserva una acción diferenciada y Generar se oculta cuando falta su permiso.

## Fuentes e historia

- Compras registradas y notas de crédito de proveedor confirmadas, incluyendo su NCF modificado.
- Clasificación estructurada PRODUCT/SERVICE de las líneas y bases netas de descuentos, capturadas al confirmar.
- Identificación y nombre del proveedor capturados al confirmar, sin reconstruir documentos anteriores desde el maestro actual.
- Impuestos del documento confirmado. Su clasificación y el tratamiento del ITBIS se definen explícitamente en la compra en borrador, sin inferencias a partir del nombre o del porcentaje.
- Aplicaciones de pagos no revertidas y pagos confirmados, con fecha y medio de pago.
- Importes y concepto ISR de retenciones efectivamente aplicadas, nunca importes calculados desde reglas actuales.
- Retenciones operativas identificadas por documento y pago, descontando hechos revertidos; los pagos bancarios netos se complementan con la retención efectiva para determinar la cobertura de la factura. Los pagos parciales con política PROPORCIONAL conservada pueden reportarse sin reconstruir distribuciones desde el catálogo.

En **Compras > Facturas de proveedores > Ver**, una compra guardada en borrador permite abrir **Datos fiscales de la compra**. Se define el tipo de costo/gasto y la clasificación/tratamiento del impuesto antes de registrar. La compra sigue siendo la fuente de verdad. El 606 no edita estos datos ni genera asientos.

V145 incorpora snapshots de compras/notas, generaciones inmutables y permiso `fiscal_606.generar`. V146 protege snapshots y clasificación de documentos confirmados. V147 conserva el concepto ISR en la regla y en el hecho aplicado; V148 adapta la captura de notas a sus estados operativos Disponible/Parcialmente aplicada/Aplicada; los hechos anteriores no se modifican. DEMO/ADMINISTRADOR recibe los permisos mediante las relaciones normales de roles y módulos.

Los documentos anteriores que no conserven snapshots se muestran con errores bloqueantes. No se inventa información histórica. Para corregirlos se utiliza el flujo autorizado de anulación/reemplazo o el procedimiento operativo que corresponda.

## Archivo y trazabilidad

La versión `DGII-606-2018-05` corresponde a períodos desde mayo de 2018 hasta el mes actual, contrastada con las publicaciones oficiales consultadas el 28/11/2026:

- [Norma 07-18, anexo A](https://dgii.gov.do/legislacion/normasGenerales/Documents/NG%20sobre%20Comprobantes%20Fiscales/Norma07-18.pdf).
- [Instructivo de llenado y envío](https://dgii.gov.do/publicacionesOficiales/bibliotecaVirtual/contribuyentes/formatoEnvioDatos/Documents/4-LlenadoyEnvioFormato606.pdf).

Se genera TXT ASCII con campos delimitados por pipe, encabezado 606/RNC/período/cantidad y 23 campos por detalle. Las fechas usan AAAAMMDD en el archivo y DD/MM/YYYY en pantalla; los importes del TXT tienen punto decimal y dos decimales, sin separadores de miles. No se sustituye el archivo por PDF o Excel. Las declaraciones sin operaciones se realizan mediante el mecanismo de declaraciones en cero de la DGII; no se crea un TXT vacío arbitrario.

Cada confirmación explícita de generación tiene su UUID de idempotencia. La misma solicitud devuelve la misma generación; una regeneración intencional crea otra entrada, sin sobrescribir archivos. Se guardan bytes, SHA-256, período, versión, identificación del emisor, usuario, cantidad y TraceId. La descarga verifica integridad y registra auditoría. La lectura de fuentes de una generación utiliza una sola consulta PostgreSQL con una visión consistente; el archivo no procede de filas enviadas por el cliente.

Los estados son EN PREPARACIÓN, VALIDADO y GENERADO. El estado GENERADO solo se muestra cuando la huella de las fuentes coincide con la generación conservada. Generar o descargar no equivale a presentar ni a obtener aceptación de la DGII. La validación local no sustituye el prevalidador ni las comprobaciones externas de RNC/NCF de la DGII.

## Límites explícitos

- Las compras en moneda distinta de DOP sin conversión histórica se bloquean; no se aplica la tasa actual.
- Las retenciones ISR históricas sin concepto fiscal se bloquean. Se configura el concepto para aplicaciones nuevas desde Retenciones; no se modifica una retención ya aplicada.
- Se bloquean retenciones sobre pagos parciales que requieran una distribución fiscal no conservada por el origen. No se distribuyen importes proporcionalmente por suposición.
- Las notas de débito de proveedor, gastos independientes y cualquier operación que aún no tenga un documento operativo integrado necesitan su adaptador específico; no se simulan documentos ausentes.
- La configuración actual distingue una clase de impuesto por documento. Documentos con tratamiento mixto, percepciones o propina requieren ampliar su información fiscal operativa antes de reportarlos; el reporte no inventa estos importes.

## Seguridad y API

La consulta requiere FISCAL y `fiscal_606.ver`; generación y descarga requieren `fiscal_606.generar`. Tenant/empresa se obtienen del principal autenticado. Se aplican restricciones de sucursal a fuentes; generación, historial y descarga requieren acceso empresarial completo para evitar archivos parciales o revelar fuentes de sucursales no autorizadas. Los POST conservan CSRF y el contrato centralizado de errores con TraceId.

- GET `/api/fiscal/606?period=2026-11&status=ERROR&supplierId=...&search=...&page=0&pageSize=10`.
- GET `/api/fiscal/606/summary?period=2026-11`.
- GET `/api/fiscal/606/incidents?period=2026-11&page=0`.
- GET `/api/fiscal/606/{id}?period=2026-11`.
- POST `/api/fiscal/606/validate` con `{ "periodo": "2026-11" }`.
- POST `/api/fiscal/606/generate` con `{ "periodo": "2026-11", "idempotencia": "UUID" }`.
- GET `/api/fiscal/606/history?period=2026-11&page=0`.
- GET `/api/fiscal/606/history/{id}/download`.

La consulta recorre las fuentes con cursor de lectura y conserva solo la página seleccionada y acumuladores para el resumen completo. El historial no carga los archivos hasta solicitar su descarga.
