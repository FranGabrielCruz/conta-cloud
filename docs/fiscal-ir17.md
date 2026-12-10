# IR-17 — consulta y trazabilidad (entrega 1)

La ruta `fiscal/ir-17` sustituye la pantalla pendiente. Implementa exclusivamente la
fase de consulta autorizada por §180 de la especificación v2 del 10/12/2026.
El usuario confirmó que no existen expediente OFV ni matriz de casillas aprobada.
No se libera cálculo, validación tributaria, preparación, remisión, pago ni rectificativa.

## Hechos y límites

- `retencion_aplicada` sigue siendo la única fuente del importe practicado.
  El read model conserva referencias e importes históricos, no crea otra retención.
  El catálogo actual no recalcula importes, bases, tasas o conceptos históricos.
- Se distinguen impuesto, dirección, concepto histórico, evento, estado y moneda.
  ISR sufrido e ITBIS son referencias separadas; tampoco se presume que todo ISR
  practicado sea elegible en IR-17 (incluido el tratamiento salarial pendiente).
- Los reversos son observaciones negativas independientes con referencia al original.
  Un reverso posterior invalida la revisión dependiente sin modificar su histórico.
- Se examinan compras registradas, pagos y asignaciones aunque no haya ISR vinculado.
  La incidencia pide revisar exigibilidad en origen: no afirma una omisión legal sin
  regla aprobada ni genera una retención para resolverla.
- Cada asignación mantiene su importe, documento, pago y fechas. No usa el total de
  la factura como base de cada parcial. Una asignación registrada o revertida en
  otro mes se observa también por ese evento, sin reemplazar su fecha de pago.
- Se observan pagos sin documento asignado y saldos sin asignar. Los candidatos
  y referencias no son montos elegibles ni se suman a retenciones.
- La fecha fiscal desconocida permanece nula. Se puede localizar el registro por
  su mes de registro, identificado como tal; no se usa ese día como fecha fiscal.
- Los hechos 609 permiten observar exterior incluso sin retención positiva.
  No se suman sus importes ISR como una segunda retención. Su clasificación no
  demuestra residencia fiscal, convenio, beneficio, elegibilidad IR-17 ni R9C.
- La nómina, los beneficios, las acreditaciones y la valoración de activos carecen
  de fuentes fiscales aprobadas. Se informa cobertura incompleta; no se infieren
  beneficios cero de una tabla vacía ni de costos operativos.

## Contexto y vista previa

Obligación `PENDIENTE`, escenario `NO_LIBERADO`, R9C `PENDIENTE_VERIFICACION`,
validación `NO_VALIDADA` y cobertura `INCOMPLETA` son dimensiones independientes.
Los indicadores de liquidación permanecen desconocidos (`—`); los agregados se
rotulan como subtotales observados y mantienen monedas/universos separados.
No se elige una versión de formulario ni se inventan números de casilla.

Vista previa, resumen y detalle usan el mismo snapshot. R9C pendiente se explica
explícitamente, sin presumir requerido en cero o no requerido. IR-6/IR-9/IR-9A/IR-9B
se identifican como soportes informativos pendientes, no como anexos remitidos.
No se genera PDF ni TXT oficial en esta entrega.

La navegación a Configuración fiscal central admite únicamente el retorno
`ir-17` y un período ISO. Settings aparece por datos empresariales realmente
configurables y solo a un editor autorizado; no por falta de reglas o expediente OFV.

## Persistencia, permisos y concurrencia

V166 crea contadores, snapshots y observaciones aislados por tenant y empresa,
con claves foráneas compuestas. Captura y auditoría son atómicas. Se usa bloqueo
transaccional por empresa/período y aislamiento `REPEATABLE_READ`; la versión se
incrementa con `UPDATE RETURNING`, nunca con `MAX+1`.
La misma revisión reutiliza su consulta. Sellar impide editar, eliminar o agregar
hechos posteriores. El historial no se recalcula al abrirse.

La revisión incluye fuentes históricas, referencias locales 606/609, cierre fiscal,
hechos empresariales y versión del extractor. Cambios ajenos a empresa/período no
invalidan indiscriminadamente las consultas. Las referencias locales no acreditan
conciliación de universos ni presentación oficial.

Cada método autoriza módulo FISCAL, empresa del contexto autenticado y acceso a
todas las sucursales. `ver`, `preview`, `validar` y `preparar` son permisos distintos.
V167 asigna los permisos mediante el rol ADMINISTRADOR de DEMO. Incluso con permiso,
`validate` y `prepare` siempre rechazan con `FISCAL_IR17_PROFILE_NOT_RELEASED`.
La UI deshabilitada no es la protección de backend.

Los endpoints `/api/fiscal/ir17` exponen contexto, captura de consulta, consulta,
preview por snapshot, historial, hechos paginados y detalle. Las respuestas de
consulta contienen capacidades del usuario actual; no se guardan permisos del
capturador como autoridad para otro usuario. La paginación de hechos e historial
es de 10 registros por defecto en BD (hechos: 10/25/50/100 configurables); los agregados comprenden el snapshot completo.
El detalle no abre documentos operativos ni datos de nómina. Solo se conserva
evidencia minimizada; los nombres e identificaciones de contrapartes no se copian.
Se auditan captura y consulta de detalle; los logs generales contienen referencias,
período y TraceId, sin importes ni datos personales.

## Liberaciones posteriores pendientes

Entrega 2 requiere contrato de casillas completo por período/perfil, fuentes
operacionales y cobertura verificadas, reconocimiento por concepto, retenciones
esperadas, parciales/acreditaciones, valoración de beneficios, moneda fiscal,
conciliación por universo y los fixtures aplicables de §179 con resultados por casilla.
Entrega 3 requiere además cotejo OFV autorizado, resolución documentada del R9C,
revisión del responsable fiscal e idempotencia, publicación y recuperación del
paquete interno con pruebas de concurrencia y seguridad. No existe preparación
implementada detrás del bloqueo ni se promete liquidación oficial.

## Fuentes consultadas el 10/12/2026

- [Catálogo DGII de formularios IR-17](https://dgii.gov.do/herramientas/formularios/formularioDeclaraciones/Paginas/impuestosRetencionesyRetribuciones.aspx)
  publica ediciones de julio 2026, junio 2025 y septiembre 2023, entre otras.
- [DGII CA5074](https://ayuda.dgii.gov.do/conversations/declaraciones-juradas-y-rectificativas/ca5074-los-anexos-del-ir17-deben-ser-remitidos-cuando-se-presenta-la-declaracin/654e98306234595e97bcfe83)
  distingue R9C de los soportes informativos.
- [DGII CA5027](https://ayuda.dgii.gov.do/conversations/declaraciones-juradas-y-rectificativas/ca5027-qu-debo-hacer-y-hasta-qu-fecha-puedo-presentar-la-declaracin-jurada-de-otras-retenciones-y-retribuciones-complementarias-ir17-a-travs-de-la-oficina-virtual/65172a68df3a4f374f2c76e9)
  incluye orientación sobre R9C en cero. Su alcance requiere cotejo para el perfil
  concreto, como señala la especificación. No se realizó envío ni pago de prueba.

Estas consultas documentales no son validación de una sesión OFV ni aprobación DGII.

## Verificación de la entrega

Regresión: 81 pruebas aprobadas. Tras ajustar paginación: 39 pruebas IR-17 aprobadas,
incluidas 14 de PostgreSQL. Últimos ajustes de contexto e interfaz: 40 pruebas
aprobadas con navegación/configuración compartida. Las ejecuciones se superponen.
Prueba de 100.000 hechos: agregado y última página en 549 ms en fixture local
revertido; no es una medición p95 ni compromiso de producción.

En navegador 8080/DEMO se verificaron consulta, incidencias, historial, retorno
desde Configuración fiscal conservando noviembre y diseño responsive. El último
ajuste del título móvil se verificó mediante DOM. Vista previa/R9C sigue pendiente
de refrescar la sesión para incorporar el permiso recién asignado al rol. No se
probó un detalle poblado en navegador; sí en PostgreSQL con fuentes operativas.
