-- Delivery one is consultation only. No fiscal profile or preparation is released.
CREATE TABLE fiscal_ir17_periodo (
 tenant_id UUID NOT NULL, empresa_id UUID NOT NULL, periodo VARCHAR(7) NOT NULL CHECK(periodo ~ '^[0-9]{4}-(0[1-9]|1[0-2])$'),
 ultima_version BIGINT NOT NULL DEFAULT 0 CHECK(ultima_version>=0),
 PRIMARY KEY(tenant_id,empresa_id,periodo),
 FOREIGN KEY(tenant_id,empresa_id) REFERENCES empresas(tenant_id,id)
);
CREATE TABLE fiscal_ir17_snapshot (
 id UUID PRIMARY KEY, tenant_id UUID NOT NULL, empresa_id UUID NOT NULL, periodo VARCHAR(7) NOT NULL,
 version BIGINT NOT NULL CHECK(version>0), revision VARCHAR(64) NOT NULL, contexto JSONB NOT NULL,
 corte TIMESTAMPTZ NOT NULL DEFAULT transaction_timestamp(), autor UUID NOT NULL REFERENCES usuarios(id), autor_nombre VARCHAR(150) NOT NULL, trace_id VARCHAR(64) NOT NULL,
 tipo VARCHAR(24) NOT NULL DEFAULT 'CONSULTA' CHECK(tipo='CONSULTA'),
 UNIQUE(tenant_id,empresa_id,id), UNIQUE(tenant_id,empresa_id,periodo,version),
 FOREIGN KEY(tenant_id,empresa_id,periodo) REFERENCES fiscal_ir17_periodo(tenant_id,empresa_id,periodo)
);
CREATE TABLE fiscal_ir17_hecho (
 id UUID NOT NULL, tenant_id UUID NOT NULL, empresa_id UUID NOT NULL, snapshot_id UUID NOT NULL,
 origen VARCHAR(40) NOT NULL, origen_id UUID NOT NULL, numero VARCHAR(100), evento VARCHAR(30) NOT NULL,
 fecha DATE, moneda VARCHAR(3), base NUMERIC(25,8), impuestos NUMERIC(25,8), importe NUMERIC(25,8),
 estado VARCHAR(40) NOT NULL, relacionado UUID, evidencia JSONB NOT NULL,
 PRIMARY KEY(snapshot_id,id), UNIQUE(snapshot_id,origen,origen_id,evento),
 FOREIGN KEY(tenant_id,empresa_id,snapshot_id) REFERENCES fiscal_ir17_snapshot(tenant_id,empresa_id,id)
);
CREATE INDEX idx_ir17_historial ON fiscal_ir17_snapshot(tenant_id,empresa_id,periodo,version DESC);
CREATE INDEX idx_ir17_hechos_pagina ON fiscal_ir17_hecho(tenant_id,empresa_id,snapshot_id,fecha,id);
CREATE FUNCTION fiscal_ir17_inmutable() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN RAISE EXCEPTION 'La consulta histórica IR-17 es inmutable'; END $$;
CREATE TRIGGER trg_ir17_snapshot_inmutable BEFORE UPDATE OR DELETE ON fiscal_ir17_snapshot FOR EACH ROW EXECUTE FUNCTION fiscal_ir17_inmutable();
CREATE TRIGGER trg_ir17_hecho_inmutable BEFORE UPDATE OR DELETE ON fiscal_ir17_hecho FOR EACH ROW EXECUTE FUNCTION fiscal_ir17_inmutable();

INSERT INTO permisos(codigo,nombre,descripcion,modulo,recurso,accion) VALUES
 ('fiscal_ir17.preview','Ver vista previa IR-17','Inspeccionar la consulta IR-17, sin liquidación definitiva','FISCAL','fiscal_ir17','preview'),
 ('fiscal_ir17.validar','Validar IR-17','Validación interna sujeta a liberación del perfil fiscal','FISCAL','fiscal_ir17','validar'),
 ('fiscal_ir17.preparar','Preparar IR-17','Preparación interna sujeta a evidencia y liberación del perfil','FISCAL','fiscal_ir17','preparar')
ON CONFLICT(codigo) DO NOTHING;
-- Preview inherits only an existing right to read this report. Sensitive write permissions are not granted automatically.
INSERT INTO rol_permisos(empresa_id,rol_id,permiso_id)
SELECT DISTINCT rp.empresa_id,rp.rol_id,n.id FROM rol_permisos rp JOIN permisos p ON p.id=rp.permiso_id
CROSS JOIN permisos n WHERE p.codigo='fiscal_ir17.ver' AND n.codigo='fiscal_ir17.preview'
ON CONFLICT(rol_id,permiso_id) DO NOTHING;

ALTER TABLE fiscal_ir17_snapshot ADD COLUMN sellado BOOLEAN NOT NULL DEFAULT FALSE;
DROP TRIGGER trg_ir17_snapshot_inmutable ON fiscal_ir17_snapshot;
UPDATE fiscal_ir17_snapshot SET sellado=TRUE;
CREATE FUNCTION fiscal_ir17_sellar_snapshot() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
 IF TG_OP='UPDATE' AND NOT OLD.sellado AND NEW.sellado
 AND (to_jsonb(NEW)-'sellado') IS NOT DISTINCT FROM (to_jsonb(OLD)-'sellado') THEN RETURN NEW; END IF;
 RAISE EXCEPTION 'La consulta histórica IR-17 es inmutable';
END $$;
CREATE TRIGGER trg_ir17_snapshot_inmutable BEFORE UPDATE OR DELETE ON fiscal_ir17_snapshot FOR EACH ROW EXECUTE FUNCTION fiscal_ir17_sellar_snapshot();
CREATE FUNCTION fiscal_ir17_insertar_hecho() RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE cerrado BOOLEAN;
BEGIN
 SELECT sellado INTO cerrado FROM fiscal_ir17_snapshot
 WHERE tenant_id=NEW.tenant_id AND empresa_id=NEW.empresa_id AND id=NEW.snapshot_id FOR SHARE;
 IF cerrado IS DISTINCT FROM FALSE THEN RAISE EXCEPTION 'La consulta IR-17 no admite nuevos hechos'; END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER trg_ir17_insertar_hecho BEFORE INSERT ON fiscal_ir17_hecho FOR EACH ROW EXECUTE FUNCTION fiscal_ir17_insertar_hecho();
