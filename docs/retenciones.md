# Fiscal > Retenciones

`/fiscal/retenciones` administra únicamente reglas fiscales empresariales. No registra pagos, no crea asientos y no elige cuentas contables. No se precargan tasas de ejemplo ni se infiere el tipo fiscal por el nombre.

El catálogo mantiene código automático, nombre, tipo ISR/ITBIS, tasa BigDecimal con hasta seis decimales, base, aplicación, dirección practicada/sufrida, descripción, estado y versión. Las listas estructuradas se centralizan en `TiposRetencion`. Las reglas protegidas se identifican mediante una propiedad explícita y no se modifican desde el mantenimiento.

El listado tiene filtros de tipo, aplicación, estado y búsqueda; pagina en base de datos, inicialmente con 10 registros, y ofrece solamente Ver retención. Editar y Activar/Desactivar están en el detalle. Los botones reutilizan el estándar 40×40 e iconos 22×22. El formulario no solicita código ni cuentas contables.

## Persistencia y seguridad

Flyway V144 incorpora `regla_retencion`, el contador transaccional y `retencion_aplicada`. Código único por tenant/empresa; creación idempotente mediante el mecanismo PostgreSQL existente. Las modificaciones y estados usan versión optimista; aplicar una regla bloquea su definición durante la construcción del snapshot. Las relaciones de aplicación están protegidas mediante FK empresarial y una clave única de origen/regla.

Se reutiliza `fiscal_retenciones.ver`; se añaden crear, editar, desactivar y aplicar. Todos se validan en servicios backend con el módulo FISCAL. DEMO/ADMINISTRADOR recibe los permisos mediante roles y entitlements normales. No hay borrado en la API. Los hechos aplicados son inmutables en PostgreSQL y conservan tipo, nombre, tasa, base, importe, moneda, dirección, modalidad, origen, actor y TraceId.

## Contrato operativo y alcance

`RetencionCalculo` separa elegibilidad, selección de base, cálculo y resultado. Solo calcula si la regla está activa, admite la operación y el adaptador confirma las condiciones. No decide obligaciones fiscales por tasas o nombres. El redondeo usa la precisión de la moneda con HALF_UP.

`RetencionAplicacionService` es un contrato interno transaccional, sin endpoint de registro manual. Actualmente puede leer bases persistidas de compras registradas y ventas confirmadas, valida empresa/tenant/sucursal y recalcula desde sus líneas e impuestos históricos. No acepta importes proporcionados por el frontend. El importe de servicios se rechaza cuando el documento no conserva información suficiente para determinar esa base.

**La conexión automática con las pantallas operativas queda para sus integraciones posteriores**, como contempla la especificación. Esta entrega no modifica netos de pagos, saldos de CxP/CxC ni contabiliza retenciones automáticamente. Los adaptadores de pagos/cobros, la determinación fiscal de condiciones y el importe de servicios requieren su integración específica. La modalidad manual/automática queda registrada cuando un adaptador autorizado utiliza el contrato. Crear una regla no aplica nada a documentos existentes ni nuevos.

606, IR-17 y la contabilización deben consumir `retencion_aplicada`, no recalcular hechos con la tasa actual del catálogo. Sus pantallas y asociaciones de cuentas no se implementan desde este catálogo. Los snapshots ya permiten múltiples retenciones por operación sin duplicar una misma regla/origen.

## API

- GET `/api/fiscal/retentions`: filtros type, application, status (booleano), search, page, pageSize.
- GET `/api/fiscal/retentions/{id}`.
- POST `/api/fiscal/retentions`: Entrada, con UUID idempotencia estable.
- PUT `/api/fiscal/retentions/{id}`: Entrada con versión leída.
- POST `/api/fiscal/retentions/{id}/activate` o `/deactivate`: `{ "version": ... }`.

Se mantienen CSRF, contrato de error seguro y TraceId del proyecto. Auditoría registra valores anterior/nuevo y eventos de mantenimiento/uso. No se proporcionan endpoints para cambiar snapshots ni registrar retenciones sin una operación validada.

## Verificación

Pruebas de campos requeridos, límites/precisión de tasa, tres bases independientes, elegibilidad, inactividad, redondeo, permisos, reglas protegidas, navegación y acciones del Grid. Las pruebas PostgreSQL cubren creación idempotente simultánea, códigos únicos, conflicto de edición, aislamiento tenant/empresa y snapshots de dos retenciones sobre una compra. Las tasas 10 %, 30 % y 18 % utilizadas en los tests son datos sintéticos de los ejemplos; no se instalan como configuración fiscal real.

## Ajuste de creación

El botón Nueva retención permanece en el encabezado para usuarios con permiso de creación, incluso cuando el catálogo está vacío o los filtros no devuelven filas. Se distingue catálogo vacío de búsqueda sin coincidencias. El formulario usa dos columnas, Estado Activa por defecto y validaciones junto a cada campo. Al crear se limpian los filtros anteriores y se busca el código generado en la primera página para mostrar la nueva fila, incluso en catálogos de más de diez reglas.

Las nuevas reglas del formulario ofrecen Compras y Ventas con las bases Monto gravado e Impuesto calculado, correspondientes a los adaptadores disponibles. La dirección se establece como Practicada para compras y Sufrida para ventas. La edición conserva las capacidades y dirección de reglas existentes. Pagos, cobros e importe de servicios requieren sus adaptadores antes de ofrecerse en nuevas reglas.
