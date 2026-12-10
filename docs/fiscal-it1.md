# IT-1: consulta y trazabilidad, entrega 1

## Alcance liberable

La especificación consolidada del 09/12/2026 permite liberar la consulta de forma
independiente (§1 y §148). El usuario confirmó que **no existe expediente de
validación contra OFV**. Se implementa esa primera entrega; no una liquidación
tributaria validada ni una declaración lista para presentar.

La ruta `/fiscal/it-1` sustituye el placeholder. Permite seleccionar MM/YYYY,
conservar una consulta del período, observar eventos y sus fuentes, abrir una
vista parcial autorizada y consultar el historial inmutable. El resumen distingue
liquidación propia y obligación como agente, con importes desconocidos «—».

No están liberados cálculo por casillas, validación de liquidación, preparación,
presentación, pagos ni rectificaciones. `Preparar IT-1` permanece deshabilitado.
Incluso con permiso, POST validate/prepare rechaza la operación con
`FISCAL_IT1_PROFILE_NOT_RELEASED`. No se generan PDF ni archivos oficiales.

## Fuentes y significado de la observación

Se consulta directamente la base operacional, sin leer totales visuales ni TXT de
606/607. Las referencias locales de esos reportes se conservan únicamente como
contexto para una conciliación futura, sin afirmar cotejo con la OFV.

| Fuente | Evento observado | Tratamiento en esta entrega |
|---|---|---|
| sales_invoice | Emisión | Base e impuestos históricos registrados, moneda y estado de origen |
| purchase_invoice | Emisión | Impuestos registrados; no se afirman elegibilidad o deducibilidad |
| sales_credit_note | Emisión/confirmación de nota | Relación explícita con factura/devolución; importe negativo, sin duplicar la devolución como otra nota |
| sales_debit_note | Nota | Relación explícita y estado; impuesto desconocido sin líneas demostrables |
| supplier_credit_note | Nota | Importes negativos y relación persistida |
| customer_receipt | Cobro | Evento separado; no se suma como nueva venta; aplicaciones conservadas |
| supplier_payment | Pago | Evento separado; no se suma como nueva compra; aplicaciones conservadas |
| retencion_aplicada | Retención | Dirección e impuesto separados; evento único por ID |
| retencion_reversion | Reverso | Evento negativo en su propio período, con enlace al hecho original |

Las fechas son las de cada **evento observado**. Una confirmación de nota sin
fecha de emisión no se presenta como fecha tributaria suplida. Los hechos de
retención sin fecha fiscal se pueden observar por su registro, conservando fecha
fiscal desconocida. Ninguna fecha se convierte en regla de nacimiento de ITBIS.

Las líneas conservan los identificadores y valores históricos disponibles de
impuesto, tasa, base e importe. No se reinterpretan con el catálogo actual. Una
columna «Impuestos de origen» puede incluir conceptos distintos de ITBIS.
Monedas, eventos, impuestos/direcciones de retención y estados no se netean
indiscriminadamente. No se aplica una tasa actual para convertir importes.

## Completitud y datos de empresa

Se reutiliza EmpresaFiscalRepository y la configuración fiscal central con
vigencia. IT-1 no hereda su obligación del resultado 606/607, de tener ventas o del
nombre de un régimen. La cobertura histórica dentro del mes y las transiciones
no verificadas se señalan como pendientes. El régimen, la actividad, los anexos,
el rol de agente y la obligación específica de IT-1 requieren su propio contrato.

La matriz conservada en cada consulta mantiene INCOMPLETA la cobertura fiscal de
ventas/notas, compras/gastos, cobros/pagos, retenciones/reversos, aduanas,
saldos/ajustes y evidencia/obligación. Contar cero filas locales no acredita cierre,
fuente completa, ausencia de arrastre ni declaración informativa sin operaciones.

El dato empresarial faltante genera una incidencia accionable. Settings utiliza
FiscalIssueActions y la ruta central, solo con permiso de edición y módulo
habilitado. `returnTo=it-1` y el período forman parte de la lista cerrada de
navegación. No se aceptan destinos externos ni empresa/tenant del cliente.

## Snapshot, historial y seguridad

V164 crea período, snapshot, hechos y permisos. V165 sella el snapshot y prohíbe
INSERT posteriores de hechos, además de UPDATE/DELETE históricos. El sellado,
los hechos, el contador y la auditoría se confirman en una transacción. No se usa
MAX+1; cada empresa/período tiene su contador y bloqueo transaccional.

La captura utiliza REPEATABLE_READ y una huella de datos normalizados, hechos
empresariales, referencias locales y versión de consulta. SHA-256 detecta cambios
en el universo específico de empresa/período; una modificación en noviembre no
invalida diciembre por una revisión global ajena. Un resultado diferente crea una
consulta nueva. Un resultado idéntico al actual reutiliza la misma consulta.
Cambios concurrentes pueden producir un conflicto serializable que debe
reintentarse actualizando; nunca se confirma una combinación parcial de fuentes.

Todas las consultas, detalles e historial usan tenant/empresa de autenticación.
Se requiere acceso a toda la empresa; un usuario restringido por sucursal no
recibe información global. Los permisos son fiscal_it1.ver, .preview, .validar y
.preparar. Ver no concede edición fiscal, vista previa, validación ni preparación.
La migración habilita preview a roles lectores existentes, sin conceder los dos
permisos de escritura. Las sesiones previas pueden requerir renovación de sus
autoridades conforme al mecanismo normal de autenticación.

Los logs contienen identificadores técnicos, período y TraceId; no se imprimen
documentos, observaciones libres ni identificaciones fiscales. Los soportes
normalizados permanecen en tablas privadas y el historial no se recalcula al abrir.
No existe borrado automático: una política de retención y conservación aprobada
es un requisito para futuras funciones administrativas de expiración.

## API

- GET `/api/fiscal/it1/context?period=YYYY-MM`
- POST `/api/fiscal/it1/snapshots` con `{ "periodo": "2026-12" }`
- GET `/api/fiscal/it1?period=YYYY-MM&page=0`
- GET `/api/fiscal/it1/preview/{snapshot}`
- GET `/api/fiscal/it1/history?period=YYYY-MM&page=0`
- GET `/api/fiscal/it1/history/{id}` y `/history/{id}/facts?page=0`
- GET `/api/fiscal/it1/history/{snapshot}/facts/{id}`
- POST `/api/fiscal/it1/validate` y `/prepare`: bloqueados por liberación pendiente.

La captura de consulta no es POST prepare: no crea una declaración ni un evento
de preparación fiscal. Su auditoría es IT1ObservedSnapshotCaptured. Los hechos se
insertan mediante una proyección SQL; el detalle se pagina en PostgreSQL, diez
filas por defecto, y los agregados recorren todo el snapshot. La tabla resumida
pagina grupos ya agregados; no se cargan todos los hechos en Java.

## Requisitos pendientes para entregas 2 y 3

No hay perfil fiscal aprobado ni valores oficiales de casillas configurables.
Antes de habilitar cálculo/validación se requiere la matriz completa de §143:
casillas y subcolumnas, etiquetas oficiales cotejadas, vigencias, tipos de captura,
fuentes, inclusión/exclusión, fechas, signos, moneda, fórmulas/dependencias,
redondeo, evidencia y pruebas por perfil. No se sustituye por el mapa parcial de
la especificación ni se inventan casillas para llenar una vista previa.

Se deben verificar por separado series B/E/mixta, deducibilidad, prorrata,
importaciones y unicidad DGA, notas/plazos, retenciones computables frente a
practicadas, saldos presentados, compensaciones, anexos e IT-H. Los escenarios
A–H de §147 son requisitos de esa entrega, no pruebas fiscales aprobadas de ésta.
Los casos sintéticos de referencia no habilitan por sí solos un perfil real.

Preparación exige además expediente OFV por período/perfil, cotejo casilla a
casilla y anexos completos, diferencias resueltas y revisión del responsable
fiscal. En esa entrega deberán habilitarse confirmación/idempotencia y conservación
de artefactos según §§103–107; actualmente no existe una preparación que se pueda
confirmar, descargar o presentar.

Referencias consultadas: [biblioteca DGII ITBIS](https://dgii.gov.do/publicacionesOficiales/bibliotecaVirtual/contribuyentes/itbis/Paginas/default.aspx) y
[instructivo IT-1 2020](https://dgii.gov.do/publicacionesOficiales/bibliotecaVirtual/contribuyentes/itbis/Documents/Instructivo%20LLENADO%20IT-1%202020.pdf).
La consulta de un instructivo no certifica equivalencia con la OFV del período.

## Verificación de la entrega 1

Ejecuciones del 09/12/2026, sin fallos, errores ni omisiones:

- `target/fiscal-it1-regression.log`: 114 pruebas de regresión de navegación,
  configuración central, 607/608 e IT-1.
- `target/fiscal-it1-delivery1-final.log`: 37 pruebas de IT-1, con 12 casos de
  PostgreSQL que incluyen impuestos históricos y agregados incompletos.
- `target/fiscal-it1-ui-final.log`: 11 pruebas finales de interfaz/API, incluida
  la ocultación de Settings para una incidencia de una consulta obsoleta.

Las suites comparten casos; sus totales no deben sumarse. Flyway validó las 165
migraciones. Los fixtures de PostgreSQL se revierten y no se presentan ante DGII.
Una prueba de snapshot sintético de 100.000 hechos midió 749 ms para agregado y
última página de diez registros. No mide captura completa ni p95 concurrente y no
constituye una garantía de rendimiento.

Revisión autenticada del 09/12/2026 en DEMO: consulta de noviembre con 11 hechos,
primera/segunda página, detalle de nota con signo negativo, historial conservado,
vista parcial Anexo A / IT-1, incidencia empresarial y navegación a configuración
central con retorno al período. El cambio por teclado se comprobó mediante entrada
nativa del navegador. Las acciones midieron 40×40 con iconos 22×22; las tarjetas
ocuparon el ancho útil y no hubo desbordamiento global en 820×1000 ni 390×844.
El viewport se restauró al finalizar. No se guardaron datos fiscales inventados.

Al retomar el 10/12/2026 la pestaña de esa sesión ya estaba cerrada. Queda pendiente
la última inspección autenticada de las etiquetas finales y de la tabla ampliada
de impuestos históricos; sus pruebas de integración y componentes ya pasaron.
