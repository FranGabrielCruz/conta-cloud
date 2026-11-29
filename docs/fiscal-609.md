# Fiscal > 609: pagos por servicios al exterior

## Fuentes y versión

Versión implementada: `DGII-609-2018-05`, aplicable desde mayo de 2018.

- [Norma General 07-2018, Anexo D](https://dgii.gov.do/legislacion/normasGenerales/Documents/NG%20sobre%20Comprobantes%20Fiscales/Norma07-18.pdf): encabezado, trece campos de detalle, catálogos de servicios y detalles, longitudes y delimitación por `|`.
- [Instructivo oficial 609](https://dgii.gov.do/publicacionesOficiales/bibliotecaVirtual/contribuyentes/formatoEnvioDatos/Documents/8-Instructivo%20Llenado%20y%20Remisi%C3%B3n%20del%20Formato%20de%20Env%C3%ADo%20de%20Pagos%20por%20Servicios%20al%20Exterior%20%28609%29.pdf): identificación extranjera, clasificación, fecha de pago y proceso de remisión.
- Catálogo global ISO 3166-1 con códigos numéricos e ISO alfa-2, obtenido de la [distribución de pycountry](https://github.com/pycountry/pycountry/blob/main/src/pycountry/databases/iso3166-1.json). Los nombres se presentan en español. No se consulta un servicio externo en ejecución.

Los catálogos internacionales son globales; los proveedores, documentos, pagos, hechos fiscales y generaciones pertenecen a tenant y empresa.

## Flujo operativo

1. En Proveedores, crear o seleccionar un proveedor de tipo Extranjero, con identificación extranjera. En su detalle, «Datos fiscales del proveedor extranjero» permite elegir país y persona física/jurídica.
2. Guardar el borrador de la factura de proveedor, utilizando su número extranjero y sin inventar un NCF dominicano.
3. Desde Ver factura, «Clasificar servicio al exterior» captura tipo, detalle fiscal y parte relacionada. La clasificación solo cambia en borrador y requiere permiso de edición de compras.
4. Registrar el documento. Se conserva el proveedor y su clasificación fiscal histórica; una factura pendiente todavía no es un pago 609.
5. Confirmar un pago total o parcial, con las retenciones seleccionadas mediante el motor existente. La misma transacción conserva el hecho fiscal por aplicación. El pago al contado también utiliza esta integración.
6. Fiscal > 609 consulta, valida y genera; no crea proveedores, pagos, retenciones ni asientos.

Las retenciones proceden de `retencion_aplicada`, con sus reglas y valores históricos. El hecho conserva sus identificadores para que futuros consumidores, incluido IR-17, consulten la misma retención. Esta entrega no implementa un segundo motor ni una declaración IR-17 independiente.

En servicios a crédito se utilizan reglas de retención al momento del pago. La confirmación impide omitir o redistribuir silenciosamente retenciones documentales históricas: ese caso requiere resolver el tratamiento mediante el flujo formal de origen. Al contado, las retenciones efectivas del documento y del pago se incorporan una sola vez.

## Importes y monedas

La aplicación al documento conserva el efectivo neto; el hecho 609 agrega una sola vez el ISR del mismo pago/documento para obtener su cobertura bruta. Cada pago parcial aporta su importe, sin repetir el total de la factura. No se aplican porcentajes fiscales implícitos desde el reporte.

Se conservan moneda original, cobertura original, tasa a moneda base, fecha de tasa, equivalente en moneda base y conversión fiscal histórica a DOP. Se reutiliza la resolución de tasas exactas directas/inversas del motor contable. Si la moneda base es distinta de DOP, debe estar configurada la moneda fiscal y su tasa para la fecha del pago. No se inventan tasas ni se consulta una tasa actual al regenerar.

El TXT utiliza importes fiscales en pesos, dos decimales, fechas `AAAAMMDD`, codificación ISO-8859-1 y líneas CRLF. Contiene exclusivamente los trece campos oficiales. Un pago sin ISR genera una advertencia para revisar su tratamiento, sin inventar una retención.

La equivalencia intermedia conserva toda su precisión decimal. El redondeo fiscal ocurre al final de la conversión, para evitar diferencias por convertir y redondear primero a una moneda base distinta de DOP.

## Integridad y reportabilidad

`fiscal_es_servicio_exterior` centraliza la exclusión mutua para servicios extranjeros sin NCF en las proyecciones 606/609. La anulación del pago o reversión de la aplicación elimina su reportabilidad; una retención revertida con pago todavía vigente genera un error de validación. Los hechos históricos permanecen inmutables.

No se reconstruyen históricos fiscales de pagos anteriores a la migración utilizando los maestros actuales. Si se paga ahora un documento histórico sin la información conservada, sus datos faltantes son incidencias bloqueantes. No se permite corregir un hecho confirmado editándolo desde el reporte.

Restricciones por ámbito, unicidad por aplicación y validación de documento/pago/proveedor impiden mezclar empresas o duplicar el mismo evento. Los servicios operativos conservan sus bloqueos, control de versión e idempotencia. La captura fiscal participa en su transacción; una falla revierte el pago y sus efectos pendientes.

## Consulta y generación

- Filtros de país, servicio, búsqueda y página afectan exclusivamente la tabla.
- Resumen, validación, vista previa y generación utilizan el período completo autorizado.
- La tabla conserva únicamente la página solicitada en memoria; la consulta recorre una proyección con cursor y tamaño de lectura acotado.
- La vista previa no crea historial. La generación vuelve a consultar y validar antes de conservar los bytes, SHA-256, versión, actor, fecha, cantidad y TraceId.
- Repetir una solicitud con la misma clave devuelve su generación; una nueva solicitud conserva una nueva versión del archivo, sin sobrescribir las anteriores.
- Descargar verifica el hash y reautoriza tenant, empresa y permiso.
- Una generación no significa presentación ni aceptación ante DGII. Un período vacío no tiene error fiscal, pero no produce un TXT arbitrario sin operaciones.

Permisos: módulo FISCAL y `fiscal_609.ver` para consulta; `fiscal_609.generar` para generación/descarga. La exportación corporativa requiere acceso a todas las sucursales. No existen excepciones de seguridad por nombre de usuario.

## Verificación

Pruebas de formato exacto, serialización histórica, dataset de 125 filas, duplicados, períodos y autorización. La integración PostgreSQL cubre documento pendiente, trece pagos parciales con retenciones, filtros, paginación, archivo completo, idempotencia, regeneración, conservación de históricos, exclusión del 606, ausencia de doble contabilización, tasa inversa y aislamiento tenant/empresa.

La comprobación visual en navegador requiere una sesión autenticada en la empresa de pruebas; no debe declararse realizada únicamente a partir de pruebas de componentes.
