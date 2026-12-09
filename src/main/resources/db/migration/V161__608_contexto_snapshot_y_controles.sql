-- Consolidated 608 v3: no export certification is inferred from old generated files.
CREATE TABLE fiscal_608_contrato (
 version VARCHAR(60) PRIMARY KEY, regla_version VARCHAR(60) NOT NULL, catalogo_version VARCHAR(60) NOT NULL,
 desde DATE NOT NULL,hasta DATE, fuente TEXT NOT NULL,
 certificacion VARCHAR(25) NOT NULL CHECK(certificacion IN ('PENDING_VALIDATION','VALIDATED','RETIRED')),
 fecha_detalle VARCHAR(25) CHECK(fecha_detalle IN ('ISSUE_DATE','CANCELLATION_DATE')),
 codificacion VARCHAR(20), salto VARCHAR(5) CHECK(salto IN ('CRLF','LF')), salto_final BOOLEAN,
 nombre_archivo VARCHAR(100), limite INTEGER NOT NULL DEFAULT 4999 CHECK(limite BETWEEN 1 AND 4999),
 generador_version VARCHAR(60) NOT NULL, evidencia JSONB, evidencia_sha256 VARCHAR(64),
 escenarios TEXT[], evidencia_desde DATE,evidencia_hasta DATE,
 CHECK(hasta IS NULL OR hasta>=desde),
 CHECK(certificacion<>'VALIDATED' OR (fecha_detalle IS NOT NULL AND codificacion IS NOT NULL AND salto IS NOT NULL
 AND salto_final IS NOT NULL AND nombre_archivo IS NOT NULL AND evidencia IS NOT NULL
 AND evidencia_sha256 ~ '^[0-9a-f]{64}$' AND cardinality(escenarios)>0 AND evidencia_desde IS NOT NULL AND evidencia_hasta IS NOT NULL))
);
INSERT INTO fiscal_608_contrato(version,regla_version,catalogo_version,desde,fuente,certificacion,generador_version)
VALUES('608-CONSOLIDADO-v3','608-NG07-2018-v3','DGII-608-2018-05','2018-05-01',
 'NG07-18 articulo 5/Anexo C e instructivo 608: fecha de detalle pendiente de reconciliacion documental y validacion externa',
 'PENDING_VALIDATION','608-SERIALIZER-v3');
CREATE TABLE fiscal_608_revision (
 tenant_id UUID NOT NULL,empresa_id UUID NOT NULL,revision BIGINT NOT NULL DEFAULT 0,
 PRIMARY KEY(tenant_id,empresa_id),FOREIGN KEY(tenant_id,empresa_id) REFERENCES empresas(tenant_id,id)
);
INSERT INTO fiscal_608_revision(tenant_id,empresa_id) SELECT tenant_id,id FROM empresas;
CREATE TABLE fiscal_608_periodo (
 tenant_id UUID NOT NULL,empresa_id UUID NOT NULL,periodo VARCHAR(7) NOT NULL,ultima_version BIGINT NOT NULL DEFAULT 0,
 PRIMARY KEY(tenant_id,empresa_id,periodo),FOREIGN KEY(tenant_id,empresa_id) REFERENCES empresas(tenant_id,id)
);
CREATE TABLE fiscal_608_dataset (
 id UUID PRIMARY KEY,tenant_id UUID NOT NULL,empresa_id UUID NOT NULL,periodo VARCHAR(7) NOT NULL,version BIGINT NOT NULL,
 source_revision BIGINT NOT NULL,estado VARCHAR(15) NOT NULL CHECK(estado IN ('DRAFT','VALID','INVALID','STALE')),
 snapshot JSONB NOT NULL,hash VARCHAR(64) NOT NULL,calculado_en TIMESTAMPTZ NOT NULL DEFAULT current_timestamp,
 usuario_id UUID NOT NULL,trace_id VARCHAR(64) NOT NULL,
 UNIQUE(tenant_id,empresa_id,id),UNIQUE(tenant_id,empresa_id,periodo,version),
 FOREIGN KEY(tenant_id,empresa_id,periodo) REFERENCES fiscal_608_periodo(tenant_id,empresa_id,periodo)
);
CREATE TRIGGER trg_608_dataset_inmutable BEFORE UPDATE OR DELETE ON fiscal_608_dataset FOR EACH ROW EXECUTE FUNCTION proteger_dataset_607();
CREATE FUNCTION revisar_fuentes_608() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE fila JSONB;t UUID;e UUID;
BEGIN
 fila:=CASE WHEN TG_OP='DELETE' THEN to_jsonb(OLD) ELSE to_jsonb(NEW) END;
 e:=CASE WHEN TG_TABLE_NAME='empresas' THEN (fila->>'id')::uuid ELSE (fila->>'empresa_id')::uuid END;
 t:=(fila->>'tenant_id')::uuid;
 IF t IS NULL AND e IS NOT NULL THEN SELECT tenant_id INTO t FROM empresas WHERE id=e; END IF;
 IF t IS NOT NULL AND e IS NOT NULL THEN
  INSERT INTO fiscal_608_revision VALUES(t,e,1) ON CONFLICT(tenant_id,empresa_id) DO UPDATE SET revision=fiscal_608_revision.revision+1;
  UPDATE fiscal_608_dataset SET estado='STALE' WHERE tenant_id=t AND empresa_id=e AND estado IN ('VALID','INVALID','DRAFT');
 END IF;
 RETURN NULL;
END $$;
DO $$ DECLARE tabla TEXT; BEGIN
 FOREACH tabla IN ARRAY ARRAY['empresas','empresa_situacion_fiscal','fiscal_anulacion','comprobante_fiscal_emitido',
 'comprobante_electronico','configuracion_ecf','secuencias','sales_invoice','sales_invoice_line','sales_payment',
 'customer_receipt_application','sales_credit_note','sales_debit_note'] LOOP
 EXECUTE format('CREATE TRIGGER trg_revision_608 AFTER INSERT OR UPDATE OR DELETE ON %I FOR EACH ROW EXECUTE FUNCTION revisar_fuentes_608()',tabla);
 END LOOP;
END $$;
CREATE FUNCTION revisar_catalogos_608() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 UPDATE fiscal_608_revision SET revision=revision+1;
 UPDATE fiscal_608_dataset SET estado='STALE' WHERE estado IN ('VALID','INVALID','DRAFT');
 RETURN NULL;
END $$;
CREATE TRIGGER trg_contrato_608_revision AFTER INSERT OR UPDATE OR DELETE ON fiscal_608_contrato FOR EACH STATEMENT EXECUTE FUNCTION revisar_catalogos_608();
CREATE TRIGGER trg_catalogo_608_revision AFTER INSERT OR UPDATE OR DELETE ON fiscal_motivo_anulacion FOR EACH STATEMENT EXECUTE FUNCTION revisar_catalogos_608();
ALTER TABLE fiscal_608_generacion ADD COLUMN dataset_id UUID,ADD COLUMN dataset_version BIGINT,
 ADD COLUMN rule_version VARCHAR(60),ADD COLUMN catalog_version VARCHAR(60),
 ADD COLUMN generation_status VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE' CHECK(generation_status='AVAILABLE'),
 ADD COLUMN validation_status VARCHAR(20) NOT NULL DEFAULT 'LEGACY_UNVERIFIED',
 ADD COLUMN idempotency_key UUID,ADD COLUMN nombre_archivo VARCHAR(150);
ALTER TABLE fiscal_608_generacion ADD CONSTRAINT fk_generacion_608_dataset FOREIGN KEY(tenant_id,empresa_id,dataset_id) REFERENCES fiscal_608_dataset(tenant_id,empresa_id,id);
CREATE UNIQUE INDEX uk_608_generacion_clave ON fiscal_608_generacion(tenant_id,empresa_id,idempotency_key) WHERE idempotency_key IS NOT NULL;
INSERT INTO permisos(codigo,nombre,descripcion,modulo,recurso,accion) VALUES
 ('fiscal_608.preview','Vista previa 608','Consultar el snapshot del periodo completo','FISCAL','fiscal_608','preview'),
 ('fiscal_608.validar','Validar 608','Crear snapshot fiscal inmutable','FISCAL','fiscal_608','validar'),
 ('fiscal_608.descargar','Descargar 608','Descargar archivo historico autorizado','FISCAL','fiscal_608','descargar') ON CONFLICT(codigo) DO NOTHING;
INSERT INTO rol_permisos(empresa_id,rol_id,permiso_id)
 SELECT r.empresa_id,r.id,p.id FROM roles r JOIN empresas e ON e.id=r.empresa_id CROSS JOIN permisos p
 WHERE upper(e.codigo)='DEMO' AND upper(r.codigo)='ADMINISTRADOR' AND p.recurso='fiscal_608'
 ON CONFLICT(rol_id,permiso_id) DO NOTHING;
