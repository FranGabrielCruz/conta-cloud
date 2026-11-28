# Centro de control e-CF

Ruta: `/fiscal/ecf`. No existe creación manual de comprobantes. La pantalla consulta documentos por fechas, tipo configurado, estado DGII y búsqueda; pagina en PostgreSQL con 10 registros iniciales. El detalle separa documento, receptor, DGII, proceso, acuse y respuesta comercial. XML, PDF y reintento aparecen únicamente cuando están disponibles y autorizados.

## Alcance implementado y conexión pendiente

Están implementados el centro de control, API, configuración por empresa y ambiente, almacenamiento de artefactos, trazabilidad, outbox transaccional, asignación e-NCF desde rangos existentes, procesamiento por etapas, reconciliación antes de reenviar, límites de intentos y permisos backend. Facturas confirmadas y notas de crédito/débito financieras registran el evento dentro de su transacción cuando la empresa tiene e-CF habilitado.

**Todavía no hay un adaptador de producción `EcfIntegracion`.** Ese puerto debe implementarse con el mapeo fiscal completo del documento operativo, autenticación, servicios DGII y representación impresa certificada. No hay un proveedor simulado en el código de aplicación. Los dobles de DGII existen únicamente dentro de las pruebas.

La empresa de pruebas todavía no dispone de ambiente ni certificado. La habilitación se rechaza mientras no exista un proveedor real disponible y configuración válida. Por tanto, esta entrega no emite comprobantes reales ni demuestra aceptación DGII. La prueba de integración del procesamiento usa respuestas controladas de prueba; no constituye certificación fiscal.

## Seguridad y datos

Las migraciones V141–V143 añaden datos específicos de e-CF sin modificar rangos existentes. Todas las consultas aplican tenant, empresa y ambiente desde contexto/configuración backend. Hay unicidad por origen y por e-NCF, restricciones de relaciones empresariales y protección de contenido fiscal, número asignado, respuesta final y XML de envíos iniciados.

`configuracion_ecf.secreto_ref` guarda únicamente el nombre de una referencia segura. No se aceptan claves privadas, contraseñas ni rutas de certificado desde la pantalla. El futuro adaptador resuelve esos secretos exclusivamente en backend; `EcfXmlSecurity` ofrece lectura XML sin DTD/XXE, validación XSD y firma PKCS#12 RSA/SHA-256 con validación de vigencia. Los mensajes de error de firma no incluyen rutas ni secretos.

Permisos: `fiscal_ecf.ver`, `fiscal_ecf.reintentar`, `fiscal_ecf.xml`, `fiscal_ecf.pdf`, `fiscal_ecf.configurar`. DEMO/ADMINISTRADOR recibe permisos y entitlement normal mediante Flyway. No se concede acceso por nombre de usuario.

## Procesamiento

El evento y su snapshot se confirman con el documento operativo. La generación/firma/red ocurren después del COMMIT en el procesador; un fallo posterior no revierte la venta. La cola usa `FOR UPDATE SKIP LOCKED` y leases; las escrituras verifican el dueño del trabajo. El contador del rango se actualiza bajo bloqueo, sin `MAX + 1`, y el e-NCF queda persistido antes de llamar al proveedor.

Antes de llamar al envío se registra el inicio y se cambia el trabajo a consulta/reconciliación. Si hay timeout o cae un worker, se consulta por TrackID o RNC/e-NCF; no se vuelve a enviar ciegamente. Los números ya confirmados no se devuelven al rango.

Parámetros centralizados: `contacloud.ecf.intervalo-ms` (30000), `contacloud.ecf.max-intentos` (10). Agotar consultas deja un error técnico reintentable, conservando el e-NCF. Aceptado, aceptado condicional y rechazado nunca admiten reenvío desde la pantalla. La respuesta comercial y el acuse se almacenan por separado; su recepción oficial corresponde al futuro adaptador/receptor.

## API

- `GET /api/fiscal/ecf?from=YYYY-MM-DD&to=YYYY-MM-DD&type=E31&dgiiStatus=ACCEPTED&search=...&page=0&pageSize=10`
- `GET /api/fiscal/ecf/availability`
- `GET /api/fiscal/ecf/{id}`
- `POST /api/fiscal/ecf/{id}/retry`
- `GET /api/fiscal/ecf/{id}/xml`
- `GET /api/fiscal/ecf/{id}/pdf`
- `GET` / `PUT /api/fiscal/ecf/configuration`

Los POST/PUT conservan la protección CSRF del proyecto. No hay endpoints para editar estados fiscales, XML ni importes. Los archivos se entregan sin caché y se autorizan nuevamente; los PDF abren en otra pestaña. Solo se ofrece representación impresa cuando existe un artefacto fiscal disponible, sin sustituirlo por el PDF operativo convencional.

## Esquemas oficiales

Se conservaron los diez XSD publicados por DGII en `src/main/resources/fiscal/dgii`, descargados el 28/11/2026. Referencia: [Documentación oficial de e-CF](https://dgii.gov.do/cicloContribuyente/facturacion/comprobantesFiscalesElectronicosE-CF/Paginas/documentacionSobreE-CF.aspx). Validar estos esquemas no sustituye las reglas fiscales ni la certificación. El adaptador debe contemplar también el flujo RFCE de consumo cuando corresponda, acuses y respuesta comercial.

Las pruebas PostgreSQL requieren `CONTACLOUD_POSTGRES_TESTS=true` y la conexión local. Se verifican empresa/tenant/ambiente, unicidad, dos workers concurrentes, rollback, trazas, timeout con reconciliación, estados finales, XML inválido, firma real verificable y certificado vencido. Los datos temporales se eliminan o revierten al finalizar.
