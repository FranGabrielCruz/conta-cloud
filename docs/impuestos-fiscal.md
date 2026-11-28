# Administración de impuestos

El catálogo existente se administra únicamente en **Fiscal > Impuestos** (`/fiscal/impuestos`). Configuración fiscal conserva Comprobantes fiscales. Las rutas `/impuestos`, `/configuracion/fiscal/impuestos` y `/configuracion-fiscal?tab=impuestos` redirigen a la nueva ubicación.

Se mantienen la entidad, tabla, identificadores, códigos persistidos, relaciones y servicios existentes. No se ejecutan migraciones ni se crean datos para reubicar la pantalla. La búsqueda admite nombre, código y la descripción existente; los filtros de estado y la paginación se resuelven en backend, con 10 registros iniciales.

El listado presenta Código, Impuesto, Tasa, Tipo y Estado. Código corresponde al valor ya guardado; continúa asignándose mediante el servicio existente, sin un nuevo catálogo de códigos. No se inventan aplicaciones ni tipos fiscales que el modelo no tiene. El formulario conserva sus campos anteriores.

Cada fila ofrece únicamente Ver impuesto. El detalle consulta nuevamente el registro y contiene Editar, Desactivar o Reactivar según permisos, con Cerrar al extremo derecho. La edición conserva el control de versión; un estado no cambia mediante el formulario de edición. No existe eliminación física desde esta administración.

Se reutilizan el módulo `IMPUESTOS` y los permisos `impuestos.*`. El permiso histórico `IMPUESTO_VER` sigue siendo válido exclusivamente para consulta. La reubicación no otorga acceso mediante el antiguo permiso del marcador `fiscal_impuestos.ver`; se requiere el permiso real del catálogo. Las operaciones se autorizan en backend y filtran tenant/empresa.

La tasa utiliza BigDecimal y se presenta con dos decimales. Los consumidores conservan sus snapshots; no se recalculan documentos emitidos por cambios posteriores en el catálogo. Las operaciones mantienen auditoría con valores anterior/nuevo, tenant, empresa, usuario y TraceId, además de logging estructurado.

Verificación: pruebas de vistas, navegación, permisos reales, servicio y una prueba PostgreSQL con factura de proveedor y producto. Esta última comprueba que cambiar/desactivar el impuesto conserva TaxId, código, referencia del producto, tasa histórica 18 % e importe histórico 1,800.00 sobre base 10,000.00, y rechaza acceso desde otra empresa/tenant.
