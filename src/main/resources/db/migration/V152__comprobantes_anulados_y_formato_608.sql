CREATE TABLE fiscal_motivo_anulacion (
 version_formato VARCHAR(40) NOT NULL,codigo VARCHAR(2) NOT NULL,nombre VARCHAR(150) NOT NULL,
 vigente_desde DATE NOT NULL,vigente_hasta DATE,activo BOOLEAN NOT NULL DEFAULT true,
 PRIMARY KEY(version_formato,codigo),CHECK(vigente_hasta IS NULL OR vigente_hasta>=vigente_desde)
);
INSERT INTO fiscal_motivo_anulacion(version_formato,codigo,nombre,vigente_desde) VALUES
 ('DGII-608-2018-05','01','Deterioro de factura preimpresa','2018-05-01'),
 ('DGII-608-2018-05','02','Errores de impresión (factura preimpresa)','2018-05-01'),
 ('DGII-608-2018-05','03','Impresión defectuosa','2018-05-01'),
 ('DGII-608-2018-05','04','Corrección de la información','2018-05-01'),
 ('DGII-608-2018-05','05','Cambio de productos','2018-05-01'),
 ('DGII-608-2018-05','06','Devolución de productos','2018-05-01'),
 ('DGII-608-2018-05','07','Omisión de productos','2018-05-01'),
 ('DGII-608-2018-05','08','Errores en secuencia de NCF','2018-05-01'),
 ('DGII-608-2018-05','09','Por cese de operaciones','2018-05-01'),
 ('DGII-608-2018-05','10','Pérdida o hurto de talonarios','2018-05-01');

CREATE TABLE comprobante_fiscal_emitido (
 id UUID PRIMARY KEY DEFAULT gen_random_uuid(),tenant_id UUID NOT NULL,empresa_id UUID NOT NULL,
 sucursal_id UUID,tipo_comprobante_id UUID NOT NULL,secuencia_id UUID NOT NULL,ncf VARCHAR(13) NOT NULL,
 fecha_emision DATE NOT NULL,tipo_nombre_snapshot VARCHAR(120) NOT NULL,prefijo_snapshot VARCHAR(20) NOT NULL,
 origen_modulo VARCHAR(30) NOT NULL,origen_tipo VARCHAR(30) NOT NULL,origen_id UUID NOT NULL,origen_numero VARCHAR(100) NOT NULL,
 estado VARCHAR(15) NOT NULL DEFAULT 'EMITIDO' CHECK(estado IN ('EMITIDO','ANULADO')),version BIGINT NOT NULL DEFAULT 0,
 emitido_por UUID NOT NULL,emitido_en TIMESTAMPTZ NOT NULL DEFAULT current_timestamp,trace_id VARCHAR(64) NOT NULL,
 UNIQUE(tenant_id,empresa_id,id),UNIQUE(tenant_id,empresa_id,ncf),UNIQUE(tenant_id,empresa_id,origen_tipo,origen_id),
 FOREIGN KEY(tenant_id,empresa_id) REFERENCES empresas(tenant_id,id),
 FOREIGN KEY(tenant_id,empresa_id,tipo_comprobante_id) REFERENCES tipos_comprobantes_fiscales(tenant_id,empresa_id,id),
 FOREIGN KEY(tenant_id,empresa_id,secuencia_id) REFERENCES secuencias(tenant_id,empresa_id,id)
);
CREATE INDEX idx_comprobante_emitido_secuencia ON comprobante_fiscal_emitido(tenant_id,empresa_id,secuencia_id,fecha_emision,id);
CREATE TABLE fiscal_anulacion (
 id UUID PRIMARY KEY DEFAULT gen_random_uuid(),tenant_id UUID NOT NULL,empresa_id UUID NOT NULL,
 comprobante_id UUID NOT NULL,sucursal_id UUID,ncf_snapshot VARCHAR(13) NOT NULL,fecha_emision DATE NOT NULL,
 tipo_nombre_snapshot VARCHAR(120) NOT NULL,prefijo_snapshot VARCHAR(20) NOT NULL,fecha_anulacion DATE NOT NULL,
 version_formato VARCHAR(40) NOT NULL,motivo_codigo VARCHAR(2) NOT NULL,motivo_snapshot VARCHAR(150) NOT NULL,
 motivo_desde DATE NOT NULL,motivo_hasta DATE,observacion VARCHAR(1000),origen_modulo VARCHAR(30) NOT NULL,origen_tipo VARCHAR(30) NOT NULL,
 origen_id UUID NOT NULL,origen_numero VARCHAR(100) NOT NULL,anulado_por UUID NOT NULL,
 anulado_en TIMESTAMPTZ NOT NULL DEFAULT current_timestamp,trace_id VARCHAR(64) NOT NULL,
 UNIQUE(tenant_id,empresa_id,id),UNIQUE(tenant_id,empresa_id,comprobante_id),UNIQUE(tenant_id,empresa_id,ncf_snapshot),
 CHECK(fecha_anulacion>=fecha_emision),
 FOREIGN KEY(tenant_id,empresa_id,comprobante_id) REFERENCES comprobante_fiscal_emitido(tenant_id,empresa_id,id),
 FOREIGN KEY(version_formato,motivo_codigo) REFERENCES fiscal_motivo_anulacion(version_formato,codigo)
);
CREATE INDEX idx_anulacion_fiscal_periodo ON fiscal_anulacion(tenant_id,empresa_id,fecha_anulacion,id);
CREATE TRIGGER trg_anulacion_fiscal_inmutable BEFORE UPDATE OR DELETE ON fiscal_anulacion FOR EACH ROW EXECUTE FUNCTION proteger_generacion_606();
CREATE FUNCTION proteger_comprobante_fiscal_emitido() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF TG_OP='DELETE' THEN RAISE EXCEPTION 'Un comprobante asignado no se elimina'; END IF;
 IF (to_jsonb(NEW)-'estado'-'version') IS DISTINCT FROM (to_jsonb(OLD)-'estado'-'version')
 OR OLD.estado='ANULADO' OR NEW.estado<>'ANULADO' OR NEW.version<>OLD.version+1 THEN
  RAISE EXCEPTION 'El comprobante asignado conserva sus datos históricos';
 END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER trg_comprobante_emitido_protegido BEFORE UPDATE OR DELETE ON comprobante_fiscal_emitido FOR EACH ROW EXECUTE FUNCTION proteger_comprobante_fiscal_emitido();
CREATE FUNCTION validar_anulacion_fiscal_coherente() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE comprobante UUID;
BEGIN
 IF TG_TABLE_NAME='fiscal_anulacion' THEN comprobante:=NEW.comprobante_id; ELSE comprobante:=NEW.id; END IF;
 IF NOT EXISTS(SELECT 1 FROM comprobante_fiscal_emitido c JOIN fiscal_anulacion a
 ON a.tenant_id=c.tenant_id AND a.empresa_id=c.empresa_id AND a.comprobante_id=c.id
 WHERE c.tenant_id=NEW.tenant_id AND c.empresa_id=NEW.empresa_id AND c.id=comprobante
 AND c.estado='ANULADO' AND a.ncf_snapshot=c.ncf AND a.origen_id=c.origen_id AND a.origen_tipo=c.origen_tipo) THEN
  RAISE EXCEPTION 'La anulación fiscal requiere un comprobante anulado coherente';
 END IF;
 RETURN NEW;
END $$;
CREATE CONSTRAINT TRIGGER trg_anulacion_coherente AFTER INSERT ON fiscal_anulacion DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION validar_anulacion_fiscal_coherente();
CREATE CONSTRAINT TRIGGER trg_comprobante_anulado_coherente AFTER UPDATE ON comprobante_fiscal_emitido DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION validar_anulacion_fiscal_coherente();

CREATE TABLE fiscal_608_generacion (
 id UUID PRIMARY KEY,tenant_id UUID NOT NULL,empresa_id UUID NOT NULL,periodo VARCHAR(7) NOT NULL,
 version_formato VARCHAR(40) NOT NULL,fecha TIMESTAMPTZ NOT NULL DEFAULT current_timestamp,usuario_id UUID NOT NULL,
 registros INTEGER NOT NULL CHECK(registros>0),hash VARCHAR(64) NOT NULL,trace_id VARCHAR(64) NOT NULL,
 archivo BYTEA NOT NULL,origen_hash VARCHAR(64) NOT NULL,identificacion_emisor VARCHAR(11) NOT NULL,
 UNIQUE(tenant_id,empresa_id,id),FOREIGN KEY(tenant_id,empresa_id) REFERENCES empresas(tenant_id,id)
);
CREATE INDEX idx_608_historial ON fiscal_608_generacion(tenant_id,empresa_id,periodo,fecha DESC);
CREATE TRIGGER trg_generacion_608_inmutable BEFORE UPDATE OR DELETE ON fiscal_608_generacion FOR EACH ROW EXECUTE FUNCTION proteger_generacion_606();
INSERT INTO permisos(codigo,nombre,descripcion,modulo,recurso,accion) VALUES
 ('fiscal_608.generar','Generar 608','Validar y generar comprobantes fiscales anulados','FISCAL','fiscal_608','generar'),
 ('secuencias.anular_comprobante','Anular comprobante NCF','Anular un NCF asignado desde su origen','SECUENCIAS','secuencias','anular_comprobante'),
 ('facturas.anular','Anular comprobante de factura','Anular comprobantes de facturas admitidas por el flujo operativo','VENTAS','facturas','anular') ON CONFLICT(codigo) DO NOTHING;
INSERT INTO rol_permisos(empresa_id,rol_id,permiso_id)
SELECT r.empresa_id,r.id,p.id FROM roles r JOIN empresas e ON e.id=r.empresa_id CROSS JOIN permisos p
WHERE upper(e.codigo)='DEMO' AND upper(r.codigo)='ADMINISTRADOR'
 AND (p.recurso='fiscal_608' OR p.codigo IN ('secuencias.anular_comprobante','facturas.anular')) ON CONFLICT(rol_id,permiso_id) DO NOTHING;
