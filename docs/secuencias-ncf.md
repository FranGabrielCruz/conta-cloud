# Secuencias NCF

La administración está en **Fiscal > NCF**, ruta `/fiscal/ncf`. Configuración fiscal mantiene únicamente Impuestos y Comprobantes fiscales. Las URL anteriores `/secuencias`, `/configuracion/fiscal/secuencias` y `/configuracion-fiscal?tab=secuencias` llevan a la nueva pantalla.

Se reutilizan `SecuenciaFiscalAdminService`, `SecuenciaService`, la tabla `secuencias`, sus identificadores y relaciones. No se crean rangos ni se modifican contadores al reubicar la pantalla. Los permisos `secuencias.*` y el módulo `SECUENCIAS` conservan su significado; cambiar de menú no concede permisos adicionales.

La consulta calcula siguiente número, disponibles, agotamiento y vencimiento en backend. La alerta utiliza `contacloud.fiscal.ncf.umbral-alerta` (25 por defecto). El Grid muestra únicamente Ver; Editar está en el detalle. Los listados se paginan en base de datos, inicialmente con 10 registros.

Flyway V140 añade `fecha_vencimiento` opcional. Los registros existentes conservan vencimiento nulo. Una secuencia vencida, agotada o inactiva y un comprobante inactivo no asignan números. Las asignaciones bloquean la secuencia dentro de la transacción; las modificaciones administrativas bloquean el registro y serializan la validación de rangos por comprobante. El índice único existente sigue impidiendo dos secuencias activas para un mismo comprobante y empresa.

Los campos estructurales de secuencias utilizadas permanecen protegidos en backend. No existe una operación para devolver números consumidos al rango. Los cambios y asignaciones registran auditoría y TraceId. Un fallo dentro de la transacción revierte la asignación que no llegó a confirmarse.

Pruebas: `NcfAdminTest`, `NcfSecurityTest`, `NcfPostgresTest`, `NcfViewTest`, `ConfiguracionFiscalValidationTest`, `MenuServiceTest`, `PhaseTwoNavigationTest`. Las pruebas PostgreSQL requieren `CONTACLOUD_POSTGRES_TESTS=true` y la configuración local de conexión; usan empresas temporales y verifican concurrencia, aislamiento, rollback y conservación de los registros anteriores.
