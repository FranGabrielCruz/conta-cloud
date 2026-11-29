# Retenciones operativas

Las reglas son configuración. `retencion_seleccion` conserva propuestas de un borrador y `retencion_aplicada` registra hechos inmutables al confirmar la operación. `retencion_reversion` conserva anulaciones sin modificar el hecho original. V149 y V150 incorporan contexto documental, momento, cobertura, fecha fiscal, versión y política histórica. Las reglas anteriores requieren una configuración explícita de momento y pagos parciales antes de utilizarse en estos flujos.

## Flujos implementados

- Compras: selección desde Ver factura en borrador; las reglas DOCUMENTO se aplican al registrar. En crédito reducen el saldo inicial, conservando el total original. En contado se descuenta del egreso y se conserva el reconocimiento completo de la compra.
- Pagos: selección sobre la distribución guardada en borrador; al confirmar se materializan las reglas PAGO y se registra el egreso neto. La aplicación de efectivo y la retención liquidan conjuntamente la cuenta por pagar.
- Cobros: selección de retenciones SUFRIDAS sobre facturas e importes a liquidar. El recibo registra efectivo neto; las retenciones y el efectivo aplicados cancelan conjuntamente la cuenta por cobrar.
- Ventas POS: selección de reglas DOCUMENTO sobre las bases del carrito verificadas por backend. La vista previa y la confirmación reutilizan el mismo cálculo comercial. En contado se cobra el neto; en crédito la retención reduce el saldo inicial. La factura conserva su total y su base histórica de servicios. Al modificar el carrito se descartan sus propuestas para evitar confirmar valores desactualizados. V151 permite representar el importe bruto y el neto por separado.
- Anulaciones: los flujos anteriores revierten el efecto en saldos y su asiento, conservando hechos y reversión auditables. Se exige período abierto.
- Impresión de cobros: la copia histórica incorpora nombre, base, tasa e importe. PDF grande y ticket separan efectivo y retenciones y muestran el total liquidado.

La política NO_PARCIALES exige cobertura completa. PROPORCIONAL utiliza redondeo acumulado por versión de regla; una modificación del catálogo no recalcula pagos anteriores. Una regla materializada al documento no vuelve a aplicarse al pago/cobro. Las selecciones y confirmaciones se serializan sobre el origen; las filas financieras se bloquean antes de contabilizar.

## Contabilidad

Los hechos generan un evento independiente de liquidación. La factura conserva su importe y su reconocimiento original. Las cuentas se resuelven por `RETENTION_ISR_PAYABLE`, `RETENTION_ITBIS_PAYABLE`, `RETENTION_ISR_RECEIVABLE` y `RETENTION_ITBIS_RECEIVABLE`, junto con las cuentas configuradas de CxP/CxC. No se incluyen cuentas ni códigos contables fijos. Con automatización activa, una configuración incompleta bloquea la transacción completa.

## Reportería

606 consume hechos por documento/pago y excluye anulaciones. `RetencionReporteService` proporciona el adaptador de hechos para 607, IR-17 e IT-1: datos históricos, paginación de diez y aislamiento de tenant/empresa/sucursal con permiso del reporte. Este adaptador no equivale a implementar ni certificar los generadores oficiales completos de esas declaraciones.

## API

La selección exige módulo FISCAL, permiso `fiscal_retenciones.aplicar` y permiso operativo del origen. Las bases e importes se obtienen del documento persistido, nunca de valores fiscales enviados libremente por el cliente.

- GET `/api/fiscal/retentions/applicable`.
- POST `/api/fiscal/retentions/calculate`.
- POST `/api/fiscal/retentions/apply`: guarda la selección en borrador; no crea todavía el hecho fiscal.
- DELETE `/api/fiscal/retentions/selections/{id}`.
- GET `/api/fiscal/retentions/operations/{tipo}/{id}/selections`.
- GET `/api/fiscal/retentions/operations/{tipo}/{id}/history`.
- GET `/api/fiscal/retentions/reports/{destino}?period=2026-11&page=0`, con destino FORMATO_607, IR17 o IT1 y permiso específico del reporte.

## Límites

Los generadores fiscales futuros deben utilizar el adaptador de hechos, sin capturar retenciones manuales duplicadas. La emisión/pago con efectivo neto cero requiere un flujo de liquidación sin movimiento financiero; los flujos actuales exigen un importe efectivo positivo. Las anulaciones conservadas por los flujos de compras, pagos y cobros no sustituyen un procedimiento fiscal de corrección de declaraciones ya presentadas.
