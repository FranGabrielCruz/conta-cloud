# Configuración fiscal empresarial central

## Pantalla y permisos

`Configuración > Configuración fiscal` (`/configuracion-fiscal`) reúne los datos
empresariales reales y conserva el catálogo existente de tipos de comprobantes.
NCF, Impuestos y Retenciones mantienen sus pantallas independientes.
`/empresa/datos-fiscales` es un alias de esta misma pantalla.

La lectura requiere el módulo CONFIGURACION y `configuracion_fiscal.ver` o
`configuracion_fiscal.editar`. Se conservan los permisos equivalentes EMPRESA_VER y
EMPRESA_EDITAR. Guardar requiere edición y acceso a toda la empresa. La migración
V163 concede los permisos nuevos únicamente a roles con los permisos empresariales
equivalentes; consultar un reporte fiscal no concede acceso a la configuración.

El backend resuelve tenant y empresa desde la autenticación. GET/PUT
`/api/configuration/fiscal` no reciben identificadores empresariales del cliente.

## Una fuente de hechos, dos reportes

`EmpresaFiscalRepository` lee la identificación existente de `empresas` y el
historial existente `empresa_situacion_fiscal`. Los repositorios 607 y 608 consumen
esta misma fuente. Reglas, formatos, snapshots, revisiones y generaciones siguen
siendo específicos de cada reporte.

La pantalla permite registrar régimen, vigencia, autorización efectiva como emisor
electrónico y su fecha de inicio, clasificación de ingreso opcional y referencia.
No expone versiones ni decisiones internas de aplicabilidad como campos editables.
Una configuración e-CF de producción habilitada impide guardar una identificación
fiscal distinta a la que utiliza esa integración.

El historial es append-only. Cada fecha de inicio sustituye la situación anterior
desde ese día hasta el siguiente inicio distinto, cuyo límite es exclusivo. Las
correcciones con la misma fecha conservan ambas entradas y resuelven la última
registrada. Así existe una sola situación efectiva por día, sin borrar auditoría ni
reescribir los snapshots o archivos conservados. Una corrección retroactiva puede
cambiar la resolución futura de ese período y exige preparar un snapshot nuevo.

## Guardado, concurrencia y auditoría

El guardado bloquea primero la revisión 607 y luego la 608, compara la versión del
formulario y actualiza identidad e historial en una transacción. El token incluye
tenant, empresa, identidad e identificadores del historial. Una edición obsoleta
devuelve HTTP 409 (`FISCAL_CONFIGURATION_CONFLICT`) y no sobrescribe el cambio.
Los triggers existentes invalidan los snapshots afectados de ambos reportes.

Se auditan datos anteriores y nuevos, usuario, empresa y TraceId; la identificación
se enmascara y la referencia libre no se imprime en logs. Si falla la transacción,
se revierten identidad, historial y revisiones.

## Navegación y presentación

607 y 608 muestran `Configurar datos fiscales` solamente ante códigos de datos
empresariales faltantes y con permiso real de edición. Un error interno de catálogo,
regla o formato no ofrece ese acceso. El backend devuelve motivos; la interfaz
elige la ruta mediante una lista cerrada.

`returnTo` solo acepta 607 o 608 y `period` utiliza año-mes ISO. Después de guardar
se vuelve al reporte y se prepara y consulta automáticamente ese período. No se
aceptan direcciones de retorno externas.

608 usa todo el ancho disponible en tarjetas, estado, Grid y paginación; los filtros
mantienen columnas independientes 3/2/1. Las filas conservan solo el ojo
`Ver comprobante`. Las incidencias se ofrecen únicamente cuando existen casos
reales. Un contexto desconocido muestra guion en Reportables, y el 607 conserva
sus cinco indicadores sin resultados calculados artificialmente.

## Verificación y límites

Las pruebas de configuración incluyen permisos de método, aislamiento entre
empresas y tenants, tokens de versión, coherencia e-CF, historial efectivo,
invalidación de ambos reportes, rollback y bloqueo frente a revisiones concurrentes.
Las pruebas de componentes cubren navegación, etiquetas y controles condicionales;
la revisión visual en navegador es una comprobación adicional independiente.

Ejecución del 09/12/2026: `target/fiscal-central-regression.log`, 197 pruebas,
sin errores, fallos ni omisiones. Incluye PostgreSQL y validación Flyway de las
163 migraciones. La revisión visual autenticada permanece pendiente.

Este cambio no certifica el contrato TXT 608 ni habilita sus operaciones pendientes
de evidencia. Los controles de liberación descritos en `fiscal-608.md` permanecen.

## Corrección del acceso contextual desde 607

La consulta paginada conserva el contexto fiscal estructurado, con motivo y
TraceId, en sus metadatos. Antes lo descartaba al construir el resumen: la vista
recibía una incidencia pero no su categoría y ocultaba el engranaje.

Los snapshots anteriores al contexto estructurado se consideran desactualizados
para consulta, preparación y vista previa/generación. Se resuelve el contexto
actual y se prepara una versión nueva; el snapshot anterior y los archivos
históricos permanecen intactos. No se modifican reglas ni catálogos fiscales.

`FiscalIssueActions` es el componente común de 607 y 608. Agrupa Eye y Settings en
ese orden, alineados a la derecha y con los mismos botones MAIN. El engranaje
del 607 requiere una incidencia CONFIGURATION_REQUIRED, un motivo empresarial
admitido y permiso de edición. Los errores internos o de documentos no ofrecen
esa navegación.

Verificación de la corrección (09/12/2026): regresión de 122 pruebas en
`target/fiscal607-settings-verified.log` y verificación final de 47 pruebas en
`target/fiscal607-settings-final.log`, ambas sin fallos ni omisiones. Las suites
comparten casos; sus totales no se suman. La última incluye snapshots anteriores
sin contexto tanto con datos fiscales completos como con configuración faltante.

Revisión autenticada en DEMO, puerto 8080: 607 muestra la incidencia empresarial,
los cinco indicadores sin calcular y Eye seguido de Settings. El detalle devuelve
una incidencia real. Se midieron ambos botones (40×40) y sus iconos (22×22), con
fondo azul/gris; escritorio 1440×960, tablet 820×1000 y móvil 390×844 sin
desbordamiento horizontal global. Settings de 607 y 608 abre la misma ruta central
con `returnTo` correspondiente y `period=2026-12`; Volver al reporte conserva
12/2026 y vuelve a consultar el 607. Se restauró el viewport al terminar.

No se completó ni guardó una situación fiscal inventada en DEMO: la persistencia,
el recálculo y la desaparición de la incidencia después del guardado se comprobaron
con fixtures transaccionales de PostgreSQL que se revierten al finalizar.
