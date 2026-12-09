# Fiscal > 608 — especificación consolidada v3

## Estado de la entrega

Consulta, trazabilidad, clasificación, conciliación de fuentes locales y snapshots versionados implementados. La exportación productiva se conserva en **PENDING_VALIDATION**. No se ha ejecutado un prevalidador del 608 ni se ha remitido información a DGII en esta revisión.

El motor de elegibilidad evalúa la vía antes de ofrecer una anulación. La ejecución de nuevas anulaciones tradicionales permanece bloqueada: falta aprobar la matriz operativa con evidencia de entrega y pruebas de todos sus efectos. La ruta electrónica se determina como orientación y se delega en e-CF; este módulo no transmite ANECF ni emite notas electrónicas.

## Decisiones y fuentes

- [Norma 07-18, artículo 5 y Anexo C](https://dgii.gov.do/legislacion/normasGenerales/Documents/NG%20sobre%20Comprobantes%20Fiscales/Norma07-18.pdf): base del reporte de anulaciones del período y de su estructura. El Anexo C describe una fecha de anulación.
- [Instructivo 608](https://dgii.gov.do/publicacionesOficiales/bibliotecaVirtual/contribuyentes/formatoEnvioDatos/Documents/3-Instructivo-de-llenado-y-env%C3%ADo-Formato-608.pdf): complemento técnico y procedimiento de envío; documenta el límite de 4,999 registros de su herramienta. La discrepancia documental sobre la fecha no se da por resuelta mediante una elección del programador.
- [Formato ANECF v1.0](https://dgii.gov.do/cicloContribuyente/facturacion/comprobantesFiscalesElectronicosE-CF/Documentacin%20sobre%20eCF/Formatos%20XML/Formato%20Anulaci%C3%B3n%20de%20e-NCF%20v1.0.pdf): distingue secuencias sin uso o comprobantes no enviados del circuito posterior al envío. La implementación conserva la incertidumbre de entrega/transmisión como revisión; no deduce ausencia de envío por falta de una respuesta.
- [DGII: serie B remanente y emisión electrónica](https://ayuda.dgii.gov.do/conversations/discusiones/envo-de-formato-608-como-facturador-electrnico-con-ncf-serie-b-disponibles/6b0458b44175d10cffff582a): el remanente sin uso no se convierte automáticamente en anulación. El escenario electrónico sin actividad tradicional reportable se diferencia de una declaración en cero.

Consulta de fuentes: 09/12/2026. Una validación sintáctica exitosa futura no resolverá por sí sola una discrepancia de interpretación fiscal.

## Dominio y alcance

`Fiscal608Motor` separa obligación (`REQUIRED`, `NOT_REQUIRED`, `REQUIRES_REVIEW`), salida (`TXT_ONLY`, `ZERO_DECLARATION`, `NONE`, `REQUIRES_REVIEW`) e integridad de datos. Los hechos se clasifican en reportables, excluidos o pendientes. Una exclusión electrónica no se contabiliza automáticamente como error.

La situación empresarial se obtiene de `empresa_situacion_fiscal`, con sus vigencias y correcciones históricas, sin reutilizar reglas del 607. El catálogo del 608 selecciona el contrato por período; ausencias, solapamientos y cambios a mitad de período requieren revisión. Los regímenes no soportados no heredan una exención por analogía.

Una secuencia sin factura tiene origen `FISCAL_SEQUENCE`, identificador de secuencia y fecha de anulación. No se exige una venta ni se presenta como emisión comercial la fecha antigua de asignación del número. No se sintetizan anulaciones a partir de contadores, vencimientos o inhabilitaciones. Las notas modificadoras tampoco se convierten en hechos 608 por su mera existencia.

## Cobertura, revisión y concurrencia

La cobertura nativa identifica `fiscal_anulacion`, `comprobante_fiscal_emitido`, `secuencias` y `comprobante_electronico`, revisión y corte fiscal en America/Santo_Domingo. Se comprueban discrepancias entre estados operativos y fiscales, anulaciones sin hecho coherente y estados electrónicos inciertos. El alcance parcial de sucursales nunca permite declarar completa una salida oficial.

Los casos de conciliación se cuentan como pendientes; aún no son hechos de anulación confirmados. Su incidencia indica el módulo de origen. No se interpreta una consulta fallida, una página vacía o un filtro sin coincidencias como cero actividad. Las nuevas fuentes de anulación deben incorporarse expresamente a la conciliación y a la revisión antes de considerarse soportadas.

V161 incorpora contratos, revisión, snapshots inmutables, permisos independientes y metadata histórica. V162 amplía la revisión a efectos operativos y períodos. Cambios de fuentes, situación fiscal, catálogo, contrato, cobros, inventario o períodos invalidan los snapshots. La validación y la publicación usan el bloqueo de revisión empresarial. El almacenamiento BYTEA y la metadata AVAILABLE se confirman en una transacción; no hay archivo público intermedio ni descarga parcial.

La generación recibe una versión explícita y serializa únicamente su snapshot. La idempotencia incluye empresa, operación, clave, período, versión y contrato. Los reintentos completados devuelven el mismo identificador; una huella diferente produce conflicto. Los TXT históricos se conservan exactamente y no se regeneran al descargar.

## Contrato técnico pendiente

`fiscal_608_contrato` comienza con fecha de detalle sin resolver y certificación pendiente. Para habilitar un contrato se exige fecha de detalle, codificación, saltos, fin de archivo, nombre, versión del generador, evidencia, hash, períodos y escenarios respaldados. Los cambios de esa metadata invalidan los snapshots.

`serializarCandidato` permite probar un contrato explícito en pruebas técnicas; no es un endpoint de exportación sin controles. La referencia `src/test/resources/fiscal/608/candidate-issue-date.txt` es interna, no un Golden File oficial aceptado. Se prueban ambas fuentes de fecha para una emisión de octubre anulada en noviembre y se rechaza inventar una emisión para secuencias sin documento.

El generador rechaza 5,000 registros sin truncar ni fragmentar. La evidencia de un único archivo no habilita todos los períodos o escenarios. `PENDING_VALIDATION` no puede convertirse en `VALIDATED` desde la interfaz ni por haber existido una generación antigua.

## API y permisos

- Consultar, aplicabilidad, resumen, excluidos, pendientes e incidencias: `fiscal_608.ver`.
- Preparar consulta: `fiscal_608.ver`; validar snapshot: `fiscal_608.validar`.
- Vista previa estructurada y TXT técnico: `fiscal_608.preview`.
- Generar: `fiscal_608.generar`; descargar archivos: `fiscal_608.descargar`.
- Evaluar o confirmar una anulación: permisos específicos del documento/NCF; la consulta de e-CF exige su propio permiso.

Rutas: `/api/fiscal/608`, `/applicability`, `/summary`, `/excluded`, `/pending`, `/issues`, `/validate`, `/preview?datasetVersion=...`, `/generate`, `/generations` y `/generations/{id}/download`. Se conservan aliases históricos cuando no debilitan la autorización. Evaluación tipada: `/api/fiscal/cancellations/evaluate`; confirmación: `/api/fiscal/cancellations`, con revisión esperada. Tenant y empresa proceden del contexto autenticado.

Los conflictos de revisión utilizan HTTP 409 y códigos específicos. Logs y auditoría técnica usan identificadores, códigos, revisión y TraceId; las observaciones se conservan en el hecho/snapshot y no se agregan a los eventos generales.

## Límites de habilitación

No hay acciones Presentar, Aceptar ni Rectificar. Generaciones anteriores no acreditan una presentación previa. Una regeneración no se etiqueta rectificativa. Una salida vacía nunca se serializa como TXT ni como rectificación. El registro y trámite de presentaciones externas pertenecen a una fase futura; esta entrega no los simula.

La habilitación de anulaciones operativas sigue pendiente de evidencia y validación integral de la matriz, incluidas entrega, cobro posterior, dos confirmaciones simultáneas, efectos de inventario/contabilidad y recuperación electrónica. Las pruebas del motor y de bloqueo no equivalen a certificar esa ejecución destructiva. La habilitación del TXT sigue pendiente de reconciliación fiscal, Golden File y procedimiento externo aplicable, con alcance explícito por versión/período/escenario.

## Verificación automática

Cobertura verificada de 125 pruebas distintas: 62 propias del 608 (14 del motor, 10 de elegibilidad, 10 del serializador candidato, 5 de autorización, 15 PostgreSQL/Flyway y 8 de componentes) y 63 regresiones del 607. La suite general de 124 pruebas y la ejecución final focalizada de 62 pruebas pasaron sin fallos ni omisiones. Logs: `target/fiscal608-v3-verified.log` y `target/fiscal608-v3-final-coverage.log`. La última prueba comprueba que un e-CF incierto no se cuente dos veces por aparecer también en el registro de hechos fiscales.

Las pruebas comprueban separación empresarial con dos empresas reales de prueba, filtros sin alterar totales, paginación en PostgreSQL, snapshots inmutables, reintentos, conflicto de huella, descarga histórica exacta tras cambios, fallo de almacenamiento sin publicación, bloqueo concurrente de revisiones, plan cambiado sin efectos y secuencia legítima sin factura ni CxC. Todas las empresas, hechos y certificaciones simuladas se revierten. La certificación de fixture es exclusivamente de prueba y no habilita exportación en la base al finalizar.

La verificación visual autenticada del navegador y la validación externa del TXT son comprobaciones separadas; esta suite no se presenta como evidencia de ninguna de ellas.
