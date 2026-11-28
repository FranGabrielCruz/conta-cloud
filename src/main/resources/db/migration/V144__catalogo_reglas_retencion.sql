CREATE TABLE retencion_secuencia (
 tenant_id UUID NOT NULL,empresa_id UUID NOT NULL,ultimo BIGINT NOT NULL DEFAULT 0,
 PRIMARY KEY(tenant_id,empresa_id),FOREIGN KEY(tenant_id,empresa_id) REFERENCES empresas(tenant_id,id)
);
CREATE TABLE regla_retencion (
 id UUID PRIMARY KEY DEFAULT gen_random_uuid(),tenant_id UUID NOT NULL,empresa_id UUID NOT NULL,
 codigo VARCHAR(30) NOT NULL,nombre VARCHAR(150) NOT NULL,
 tipo VARCHAR(20) NOT NULL CHECK(tipo IN ('ISR','ITBIS')),
 tasa NUMERIC(9,6) NOT NULL CHECK(tasa BETWEEN 0 AND 100),
 base VARCHAR(30) NOT NULL CHECK(base IN ('MONTO_GRAVADO','IMPORTE_SERVICIO','IMPUESTO_CALCULADO')),
 aplicacion VARCHAR(30) NOT NULL CHECK(aplicacion IN ('COMPRAS','PAGOS','VENTAS','COBROS','COMPRAS_PAGOS','VENTAS_COBROS')),
 direccion VARCHAR(20) NOT NULL CHECK(direccion IN ('PRACTICADA','SUFRIDA')),
 descripcion VARCHAR(1000),activa BOOLEAN NOT NULL DEFAULT TRUE,protegida BOOLEAN NOT NULL DEFAULT FALSE,
 version BIGINT NOT NULL DEFAULT 0,creado_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,creado_por UUID NOT NULL,
 actualizado_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,actualizado_por UUID NOT NULL,
 UNIQUE(tenant_id,empresa_id,id),UNIQUE(tenant_id,empresa_id,codigo),
 FOREIGN KEY(tenant_id,empresa_id) REFERENCES empresas(tenant_id,id)
);
CREATE INDEX idx_retencion_catalogo ON regla_retencion(tenant_id,empresa_id,activa,tipo,aplicacion);
CREATE TABLE retencion_aplicada (
 id UUID PRIMARY KEY DEFAULT gen_random_uuid(),tenant_id UUID NOT NULL,empresa_id UUID NOT NULL,regla_id UUID NOT NULL,
 origen_tipo VARCHAR(20) NOT NULL,origen_id UUID NOT NULL,origen_numero VARCHAR(100) NOT NULL,moneda VARCHAR(3) NOT NULL,
 direccion VARCHAR(20) NOT NULL,tipo_snapshot VARCHAR(20) NOT NULL,nombre_snapshot VARCHAR(150) NOT NULL,
 tasa_snapshot NUMERIC(9,6) NOT NULL,base_snapshot VARCHAR(30) NOT NULL,
 base_importe NUMERIC(19,4) NOT NULL CHECK(base_importe>=0),importe NUMERIC(19,4) NOT NULL CHECK(importe>=0),
 modo VARCHAR(20) NOT NULL CHECK(modo IN ('MANUAL','AUTOMATICA')),aplicada_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
 aplicada_por UUID NOT NULL,trace_id VARCHAR(64) NOT NULL,
 UNIQUE(tenant_id,empresa_id,origen_tipo,origen_id,regla_id),
 FOREIGN KEY(tenant_id,empresa_id,regla_id) REFERENCES regla_retencion(tenant_id,empresa_id,id)
);
CREATE INDEX idx_retencion_aplicada_fecha ON retencion_aplicada(tenant_id,empresa_id,aplicada_en);
CREATE INDEX idx_retencion_aplicada_origen ON retencion_aplicada(tenant_id,empresa_id,origen_id);
CREATE FUNCTION proteger_retencion_historica() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN RAISE EXCEPTION 'Las retenciones aplicadas son hechos fiscales inmutables'; END $$;
CREATE TRIGGER trg_retencion_historica BEFORE UPDATE OR DELETE ON retencion_aplicada FOR EACH ROW EXECUTE FUNCTION proteger_retencion_historica();

INSERT INTO permisos(codigo,nombre,descripcion,modulo,recurso,accion) VALUES
 ('fiscal_retenciones.crear','Crear reglas de retención','Crear configuración fiscal de retenciones','FISCAL','fiscal_retenciones','crear'),
 ('fiscal_retenciones.editar','Editar reglas de retención','Modificar reglas fiscales autorizadas','FISCAL','fiscal_retenciones','editar'),
 ('fiscal_retenciones.desactivar','Activar o desactivar retenciones','Cambiar disponibilidad de reglas fiscales','FISCAL','fiscal_retenciones','desactivar'),
 ('fiscal_retenciones.aplicar','Aplicar retenciones desde operaciones','Consumir reglas desde operaciones autorizadas','FISCAL','fiscal_retenciones','aplicar')
ON CONFLICT(codigo) DO NOTHING;
INSERT INTO rol_permisos(empresa_id,rol_id,permiso_id)
SELECT r.empresa_id,r.id,p.id FROM roles r JOIN empresas e ON e.id=r.empresa_id CROSS JOIN permisos p
WHERE upper(e.codigo)='DEMO' AND upper(r.codigo)='ADMINISTRADOR' AND p.recurso='fiscal_retenciones'
ON CONFLICT(rol_id,permiso_id) DO NOTHING;
INSERT INTO empresa_modulos(tenant_id,empresa_id,module_key,enabled)
SELECT tenant_id,id,'FISCAL',TRUE FROM empresas WHERE upper(codigo)='DEMO'
ON CONFLICT(empresa_id,module_key) DO UPDATE SET enabled=TRUE;
