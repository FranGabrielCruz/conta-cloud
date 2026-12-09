# Fiscal 607 — implementación y verificación

## Uso

Ruta: `/fiscal/607`. Seleccionar el período MM/YYYY; revisar aplicabilidad e incidencias; validar el período completo; consultar la vista previa; generar la salida correspondiente. Los filtros de cliente, comprobante, ingreso y paginación afectan exclusivamente la consulta. No existe creación, edición ni eliminación de filas fiscales.

La configuración histórica se registra en `/fiscal/607/configuracion` con régimen, modalidad, tipo de ingreso operativo y referencia. No se presupone el régimen de una empresa. Los impuestos requieren clasificación fiscal explícita (ITBIS, ISC, otros, propina); una tasa porcentual no determina su naturaleza. Una nueva vigencia sustituye una configuración abierta anterior sin modificarla. No se permiten solapamientos finitos.

La clasificación del ingreso se corrige en `/ventas/clasificacion-fiscal/{INVOICE|CREDIT_NOTE|DEBIT_NOTE}/{id}`, enlazado desde las consultas operativas de facturas, devoluciones y notas de débito. Exige permiso de configuración fiscal y acceso al documento original; mantiene revisión optimista y auditoría. No cambia importes, inventario, asientos ni saldos. Facturas usan su clasificación o el ingreso operativo configurado; notas de crédito heredan la clasificación del origen cuando no tienen una propia; notas de débito requieren clasificación explícita.

## Salidas

| Estado de salida | Comportamiento |
|---|---|
| TXT_ONLY | Solo registros individuales, archivo ASCII de 23 campos |
| TXT_AND_SUMMARY | TXT individual y Resumen General de Facturas de Consumo conservados por separado |
| SUMMARY_ONLY | Resumen de 13 conceptos, sin archivo ni hash ficticios |
| ZERO_ACTIVITY | Orientación a Declaraciones en Cero, sin TXT vacío |

APPLICABLE, NOT_APPLICABLE y REQUIRES_REVIEW son estados independientes de esas salidas. Modalidad mixta, régimen no resuelto, contradicciones o ausencia de configuración requieren revisión y bloquean la generación. Facturación totalmente electrónica sin documentos convencionales produce NOT_APPLICABLE según la política histórica configurada. RFCE no se mezcla con el resumen 607.

## Fuentes y trazabilidad

Una única proyección reúne facturas confirmadas, devoluciones/notas de crédito, notas de débito, NCF emitidos, cobros, aplicaciones y retenciones SUFRIDA no revertidas. No crea operaciones financieras. La fecha original se conserva. Un cobro posterior sin retención no crea ocurrencia. La retención posterior crea una ocurrencia informativa con ingreso económico cero. Retenciones parciales se consolidan por documento y mes, con última fecha y todos sus identificadores; las formas de un cobro con ITBIS e ISR se suman una sola vez.

Moneda de operación, base y fiscal DOP son independientes. Documentos nuevos capturan la conversión original→base y original→DOP al confirmar, con fecha/fuente históricas. Documentos heredados usan únicamente tasa de la fecha exacta o DOP=1; una tasa faltante impide generar. No se usa la tasa actual ni se inventa la moneda base histórica. Las retenciones utilizan la tasa de su propia fecha fiscal. El redondeo fiscal central es HALF_UP a dos decimales. NULL conserva su significado; percepciones de ITBIS/ISR deben estar vacías en esta versión, incluso si el importe es cero.

Las notas de crédito se reportan individualmente, también cuando modifican consumo por debajo del umbral. El validador oficial admite una nota de crédito de consumo sin identificación original. Sus formas de pago permanecen vacías; una nota de débito sí requiere formas conciliadas. NCF modificado y vínculo al documento original son obligatorios para ambas notas.

## Versiones y seguridad

Migraciones V155, V156, V157 y V158: motor/snapshots/historial/permisos, clasificación en origen, evidencia de prevalidación y corrección auditada de su fecha UTC. Reglas normativas: DGII-607-2018-05 (mayo–junio 2018, umbral DOP 50 000) y DGII-607-2018-07 (desde julio 2018, DOP 250 000). Layout: DGII-607-2018-NG05-2019.

Datasets DRAFT, VALID, INVALID y STALE preservan contenido, versión, revisión de fuentes y hash. Cualquier modificación de una fuente fiscal invalida conservadoramente los datasets de esa empresa, incluidos otros períodos. Validar y generar bloquean la revisión de empresa durante la transacción; una escritura concurrente no puede consumirse parcialmente. Una versión obsoleta devuelve HTTP 409, código FISCAL_607_DATASET_STALE. Se exige revalidación. Preview y TXT usan el mismo snapshot.

Generaciones inmutables conservan bytes originales, SHA-256, resumen, reglas, versión, usuario, fecha e identificación de traza. Una nueva generación no sobrescribe otra. La descarga verifica el hash de los bytes y conserva la identificación del emisor histórico. Reintentos idempotentes recuperan el mismo resultado.

Permisos: fiscal_607.ver, fiscal_607.validar, fiscal_607.generar, fiscal_607.descargar_historial y fiscal_607.configurar. Configurar impuestos exige además impuestos.editar. Todos los endpoints aplican módulo FISCAL, tenant y empresa. Los usuarios limitados a sucursales pueden consultar únicamente sus fuentes; no preparan ni descargan una declaración oficial incompleta.

## Contrato

Base `/api/fiscal/607`; controladores Fiscal607Controller y Fiscal607OrigenController. Consultas de aplicabilidad, resumen, consumo, detalle e incidencias; preparación DRAFT; validación; preview de snapshot/TXT; generación idempotente; historial paginado y descarga original. La consulta de un snapshot vigente filtra y pagina su JSONB en PostgreSQL. La respuesta paginada no vuelve a adjuntar la lista completa de operaciones.

## Verificación ejecutada

- 47 pruebas propias: reglas, límites, notas, retenciones, monedas, golden file, permisos, interfaz de componentes y 20 pruebas PostgreSQL/Flyway. Cero fallos y cero omitidas.
- 48 regresiones relacionadas: 606/608/609, clasificación de errores, consultas de facturas y notas de débito. Cero fallos y cero omitidas.
- Prevalidador DGII original 4.0.0.9: 15 TXT válidos aceptados y dos controles deliberadamente inválidos rechazados. Evidencia, hashes e inputs sintéticos en [evidence/fiscal607/result.json](evidence/fiscal607/result.json). Incluye mayo 2018, límite actual, notas de crédito/débito, consumidor anónimo, retención inicial/posterior/parcial, impuestos, múltiples pagos y EUR→DOP con base USD distinta.
- Golden file: encabezado, 23 posiciones, vacíos, escala decimal, ASCII y CRLF sin salto final.
- PostgreSQL: aislamiento tenant/empresa/sucursales, revisión concurrente, SQL nativo, clasificación sin alterar importes, invalidación, versiones atómicas, paginación, idempotencia y almacenamiento inmutable. Cada fixture se revierte en una transacción; no deja ventas de prueba.

Los tests del flujo fiscal usan DTOs controlados salvo los casos de proyección/clasificación nativa. Esto no acredita un E2E financiero completo desde emisión y cobro mediante todos los servicios operativos. La revisión visual autenticada está pendiente de una sesión de ContaCloud iniciada en el navegador; la prueba de componentes no sustituye esa revisión.

## Simplificación de la pantalla — 08/12/2026

La mejora modifica la presentación de `Fiscal607View` y sus estilos, sin modificar el motor, contratos fiscales, repositorios ni servicios de generación. El encabezado incorpora Historial como acción iconográfica. El resumen conserva cinco indicadores y un único mensaje operativo, con prioridad para errores bloqueantes y revisión antes de afirmar que no hay operaciones.

Los estados desactualizados se expresan como «La información fiscal cambió. Valida nuevamente antes de generar». La validación sigue siendo explícita y la disponibilidad de generación conserva las condiciones de versión válida, aplicabilidad y motivo de bloqueo del backend. Las advertencias no bloqueantes no introducen una prohibición nueva.

Las versiones y hashes permanecen en las consultas de detalle e historial. Abrir el historial invoca únicamente su consulta, sin preparar ni validar el dataset. Las incidencias conservan severidad, bloqueo y acceso al documento de origen; los filtros secundarios siguen afectando únicamente la tabla.

Las pruebas de componentes cubren estado único, revisión frente a salida vacía, errores, advertencias, desactualización, no aplicabilidad, cinco indicadores, contexto de retención posterior, vacíos por filtros y orden de acciones. La revisión visual autenticada en navegador sigue siendo una comprobación separada.

Validación de este ajuste: 38 pruebas automáticas aprobadas (12 de presentación y 26 de reglas, formato, archivos de referencia y autorización), sin fallos ni omisiones.

## Reproducir la prevalidación

1. Ejecutar Fiscal607OfficialFilesTest; genera `target/fiscal607-build/official-java-cases`.
2. Descargar el ZIP oficial y extraer el ejecutable y su DLL manteniendo intactos los binarios. No se incluye software propietario en el repositorio.
3. Ejecutar Windows PowerShell con `tools/fiscal607/verify-official.ps1 -OfficialExe <ruta/DGII.PreValidado.exe> -Manifest target/fiscal607-build/official-java-cases/manifest.json -Report <ruta/result.json>`.
4. El script invoca localmente el parser oficial original en una instancia que nunca muestra ventana. No instala, no modifica el programa, no transmite datos ni presenta declaraciones. Verificar versión, hash del ejecutable, 17 resultados y controles negativos. La evidencia archivada incluye hashes de cada archivo.

La migración V157 habilita exactamente el par layout/regla respaldado por esa evidencia. Una versión sin evidencia permanece bloqueada aunque el dataset esté VALID. Prevalidación técnica, generación y descarga no representan presentación ni aceptación de la DGII.

## Resolución automática del contexto — 09/12/2026

El 607 ya no utiliza `fiscal_607_politica` para decidir su aplicabilidad. Las políticas anteriores se conservan como evidencia histórica y el endpoint de escritura rechaza nuevas decisiones manuales. La pantalla antigua queda limitada a la clasificación semántica de impuestos.

`Fiscal607ContextResolver` combina la empresa autenticada, sus hechos fiscales con vigencia, las reglas normativas y el catálogo de formatos. No deduce una autorización fiscal a partir de la habilitación técnica ni del ambiente de certificación e-CF. Los datos reales se registran en **Datos de empresa > Datos fiscales y vigencias**, con autorización `EMPRESA_EDITAR`, referencia y auditoría. No se inventan hechos fiscales de empresas existentes ni se convierte una política manual anterior en autorización DGII.

`empresa_situacion_fiscal` conserva registros inmutables y correcciones anexadas; para una fecha de vigencia idéntica se utiliza la corrección registrada más reciente. El inicio de emisor electrónico se aplica desde su fecha efectiva. Un cambio de régimen dentro del mes que no pueda resolverse de forma segura requiere revisión. Los regímenes distintos del general permanecen sujetos a revisión explícita, sin asumir exenciones.

El catálogo resuelve versiones por cobertura completa del período. La ausencia, ambigüedad o incompatibilidad de una regla o formato es un problema interno, con mensaje seguro y TraceId, sin pedir al usuario seleccionar versiones. Las fechas no se resuelven mediante condiciones por año.

Los comprobantes electrónicos no se incluyen en el TXT 607. Los documentos convencionales reportables conservan su obligación incluso cuando la empresa ya es electrónica; un período íntegramente electrónico sin documentos convencionales reportables resulta no aplicable. La evidencia electrónica anterior al inicio declarado provoca revisión, sin alterar los documentos de origen. Esta distinción sigue la orientación DGII sobre reportar únicamente los comprobantes no electrónicos en 607.

`GET /api/fiscal/607/context?period=YYYY-MM` expone la resolución, su causa concreta y el destino de configuración únicamente cuando el usuario tiene permiso para utilizarlo. Los snapshots conservan el contexto, identificador de la situación fiscal, fechas, versiones, revisión y hash. La migración V159 invalida las resoluciones manuales anteriores sin reescribir archivos; V160 ordena las correcciones registradas dentro de una transacción. Los cambios fiscales y del catálogo invalidan datasets mediante la revisión existente; generación y vista previa siguen bloqueadas ante datos desactualizados o contexto sin resolver.

Las incidencias de configuración se contabilizan como bloqueantes. La pantalla muestra **—** para resultados desconocidos, sin confundirlos con un cero calculado. Las causas de prevalidación pendiente y dataset desactualizado también aparecen en la consulta de incidencias.

Verificación automática del ajuste: **78 pruebas aprobadas**, sin fallos ni omisiones: 14 de resolución del contexto, 8 de autorización, 16 del motor, 4 de formato, 1 de archivos de referencia, 23 sobre PostgreSQL/Flyway y 12 de componentes de interfaz. Las pruebas de PostgreSQL aplicaron V159/V160 y revirtieron sus datos de prueba. Incluyen correcciones de hechos fiscales, recuperación automática, invalidación de snapshots, archivos históricos inmutables, concurrencia y separación empresarial. Log local: `target/fiscal607-context-final.log`. La comprobación visual autenticada es independiente de esta suite.

- [DGII: 607 y comprobantes no electrónicos](https://ayuda.dgii.gov.do/conversations/discusiones/formato-607-error-en-la-columna-3/69d43f50ef08b45eb0040efc).
- [DGII: preguntas frecuentes generales de e-CF](https://dgii.gov.do/cicloContribuyente/facturacion/comprobantesFiscalesElectronicosE-CF/Preguntas%20frecuentes/Generales/Preguntas%20Frecuentes%20e-CF%20Generales.pdf).

## Fuentes oficiales consultadas

- [Herramientas de prevalidación DGII](https://dgii.gov.do/herramientas/formularios/pre-validacion/Paginas/default.aspx).
- [Distribución oficial Pre_Validado.zip](https://dgii.gov.do/herramientas/formularios/pre-validacion/Documents/Pre_Validado.zip).
- [Instructivo de llenado y envío 607](https://dgii.gov.do/publicacionesOficiales/bibliotecaVirtual/contribuyentes/formatoEnvioDatos/Documents/5-InstructivoLlenadoyenvioFomato607.pdf).
- [Libro oficial 607 NG07-2018 / NG05-2019](https://www.dgii.gov.do/herramientas/formularios/formatoEnvioDatos/Documents/Formato%20de%20ventas%20bienes%20y%20servicios/Formato-de-Envio-607-%28NG-07-2018-y-05-2019%29.zip).
- [Orientación oficial sobre facturación electrónica, 30/11/2026](https://dgii.gov.do/noticias/Paginas/Nuevos-plazos-Facturacion-Electronica-colmados-pymes-otros-sectores.aspx).
