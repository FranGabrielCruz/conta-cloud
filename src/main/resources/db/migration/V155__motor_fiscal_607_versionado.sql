-- Rules are global normative metadata. All operational data is scoped by tenant and company.
CREATE TABLE fiscal_607_regla (
 version VARCHAR(60) PRIMARY KEY,desde DATE NOT NULL,hasta DATE,umbral NUMERIC(19,2) NOT NULL CHECK(umbral>0),
 moneda VARCHAR(3) NOT NULL,formato VARCHAR(60) NOT NULL,politica_retencion VARCHAR(80) NOT NULL,referencia TEXT NOT NULL,
 CHECK(hasta IS NULL OR hasta>=desde)
);
INSERT INTO fiscal_607_regla VALUES
 ('DGII-607-2018-05','2018-05-01','2018-06-30',50000,'DOP','DGII-607-2018-NG05-2019','DOCUMENTO_MES_ULTIMA_FECHA',
 'https://dgii.gov.do/publicacionesOficiales/bibliotecaVirtual/contribuyentes/formatoEnvioDatos/Documents/5-InstructivoLlenadoyenvioFomato607.pdf'),
 ('DGII-607-2018-07','2018-07-01',NULL,250000,'DOP','DGII-607-2018-NG05-2019','DOCUMENTO_MES_ULTIMA_FECHA',
 'https://dgii.gov.do/publicacionesOficiales/bibliotecaVirtual/contribuyentes/formatoEnvioDatos/Documents/5-InstructivoLlenadoyenvioFomato607.pdf');
CREATE TABLE fiscal_607_politica (
 id UUID PRIMARY KEY,tenant_id UUID NOT NULL,empresa_id UUID NOT NULL,desde DATE NOT NULL,hasta DATE,
 regimen VARCHAR(30) NOT NULL CHECK(regimen IN ('GENERAL','REQUIERE_REVISION')),
 modalidad VARCHAR(30) NOT NULL CHECK(modalidad IN ('TRADICIONAL','MIXTA','ELECTRONICA_TOTAL')),
 ingreso_operativo VARCHAR(1) NOT NULL CHECK(ingreso_operativo IN ('1','2','3','4','5','6')),
 referencia VARCHAR(1000) NOT NULL,creada_por UUID NOT NULL,creada_en TIMESTAMPTZ NOT NULL DEFAULT current_timestamp,
 CHECK(hasta IS NULL OR hasta>=desde),UNIQUE(tenant_id,empresa_id,desde),
 FOREIGN KEY(tenant_id,empresa_id) REFERENCES empresas(tenant_id,id)
);
CREATE TABLE fiscal_607_revision (
 tenant_id UUID NOT NULL,empresa_id UUID NOT NULL,revision BIGINT NOT NULL DEFAULT 0,
 PRIMARY KEY(tenant_id,empresa_id),FOREIGN KEY(tenant_id,empresa_id) REFERENCES empresas(tenant_id,id)
);
INSERT INTO fiscal_607_revision(tenant_id,empresa_id) SELECT tenant_id,id FROM empresas;
CREATE TABLE fiscal_607_periodo (
 tenant_id UUID NOT NULL,empresa_id UUID NOT NULL,periodo VARCHAR(7) NOT NULL,ultima_version BIGINT NOT NULL DEFAULT 0,
 PRIMARY KEY(tenant_id,empresa_id,periodo),FOREIGN KEY(tenant_id,empresa_id) REFERENCES empresas(tenant_id,id)
);
CREATE TABLE fiscal_607_dataset (
 id UUID PRIMARY KEY,tenant_id UUID NOT NULL,empresa_id UUID NOT NULL,periodo VARCHAR(7) NOT NULL,version BIGINT NOT NULL,
 source_revision BIGINT NOT NULL,estado VARCHAR(12) NOT NULL CHECK(estado IN ('DRAFT','VALID','INVALID','STALE')),
 hash VARCHAR(64) NOT NULL,format_version VARCHAR(60) NOT NULL,rule_version VARCHAR(60) NOT NULL,
 calculada_en TIMESTAMPTZ NOT NULL DEFAULT current_timestamp,usuario_id UUID NOT NULL,snapshot JSONB NOT NULL,
 UNIQUE(tenant_id,empresa_id,id),UNIQUE(tenant_id,empresa_id,periodo,version),
 FOREIGN KEY(tenant_id,empresa_id,periodo) REFERENCES fiscal_607_periodo(tenant_id,empresa_id,periodo)
);
CREATE TABLE fiscal_607_generacion (
 id UUID PRIMARY KEY,tenant_id UUID NOT NULL,empresa_id UUID NOT NULL,periodo VARCHAR(7) NOT NULL,dataset_id UUID NOT NULL,
 dataset_version BIGINT NOT NULL,format_version VARCHAR(60) NOT NULL,rule_version VARCHAR(60) NOT NULL,
 output_mode VARCHAR(24) NOT NULL CHECK(output_mode IN ('TXT_ONLY','TXT_AND_SUMMARY','SUMMARY_ONLY')),
 generada_en TIMESTAMPTZ NOT NULL DEFAULT current_timestamp,usuario_id UUID NOT NULL,registros INTEGER NOT NULL CHECK(registros>=0),
 validation_status VARCHAR(10) NOT NULL CHECK(validation_status='VALID'),hash VARCHAR(64),archivo BYTEA,resumen JSONB NOT NULL,
 trace_id VARCHAR(64) NOT NULL,UNIQUE(tenant_id,empresa_id,id),
 FOREIGN KEY(tenant_id,empresa_id,dataset_id) REFERENCES fiscal_607_dataset(tenant_id,empresa_id,id),
 CHECK((output_mode='SUMMARY_ONLY' AND archivo IS NULL AND hash IS NULL AND registros=0) OR
       (output_mode IN ('TXT_ONLY','TXT_AND_SUMMARY') AND archivo IS NOT NULL AND hash IS NOT NULL AND registros>0))
);
CREATE INDEX idx_607_dataset_periodo ON fiscal_607_dataset(tenant_id,empresa_id,periodo,version DESC);
CREATE INDEX idx_607_generacion_periodo ON fiscal_607_generacion(tenant_id,empresa_id,periodo,generada_en DESC,id);
CREATE FUNCTION proteger_historial_607() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN RAISE EXCEPTION 'El historial fiscal 607 es inmutable'; END $$;
CREATE TRIGGER trg_607_generacion_inmutable BEFORE UPDATE OR DELETE ON fiscal_607_generacion FOR EACH ROW EXECUTE FUNCTION proteger_historial_607();
CREATE TRIGGER trg_607_politica_inmutable BEFORE UPDATE OR DELETE ON fiscal_607_politica FOR EACH ROW EXECUTE FUNCTION proteger_historial_607();
CREATE TRIGGER trg_607_regla_inmutable BEFORE UPDATE OR DELETE ON fiscal_607_regla FOR EACH ROW EXECUTE FUNCTION proteger_historial_607();
CREATE FUNCTION proteger_dataset_607() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF TG_OP='UPDATE' AND NEW.estado='STALE' AND (to_jsonb(NEW)-'estado')=(to_jsonb(OLD)-'estado') THEN RETURN NEW; END IF;
 RAISE EXCEPTION 'El snapshot fiscal 607 es inmutable';
END $$;
CREATE TRIGGER trg_607_dataset_inmutable BEFORE UPDATE OR DELETE ON fiscal_607_dataset FOR EACH ROW EXECUTE FUNCTION proteger_dataset_607();
-- Conservative company revision fences validation/generation against source writes, including late retentions.
CREATE FUNCTION revisar_fuentes_607() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE fila JSONB;t UUID;e UUID;
BEGIN
 fila:=CASE WHEN TG_OP='DELETE' THEN to_jsonb(OLD) ELSE to_jsonb(NEW) END;
 e:=CASE WHEN TG_TABLE_NAME='empresas' THEN (fila->>'id')::uuid ELSE (fila->>'empresa_id')::uuid END;
 t:=(fila->>'tenant_id')::uuid;
 IF t IS NULL AND e IS NOT NULL THEN SELECT tenant_id INTO t FROM empresas WHERE id=e; END IF;
 IF t IS NOT NULL AND e IS NOT NULL THEN
  INSERT INTO fiscal_607_revision(tenant_id,empresa_id,revision) VALUES(t,e,1)
  ON CONFLICT(tenant_id,empresa_id) DO UPDATE SET revision=fiscal_607_revision.revision+1;
  UPDATE fiscal_607_dataset SET estado='STALE' WHERE tenant_id=t AND empresa_id=e AND estado IN ('VALID','INVALID','DRAFT');
 END IF;
 RETURN NULL;
END $$;
DO $$ DECLARE tabla TEXT; BEGIN
 FOREACH tabla IN ARRAY ARRAY['sales_invoice','sales_invoice_line','sales_payment','sales_payment_application',
 'sales_return','sales_return_line','sales_debit_note','sales_debit_note_line','sales_debit_note_payment',
 'customer_receipt','customer_receipt_application','customer_receipt_payment','retencion_aplicada','retencion_reversion',
 'customer','impuestos','tasas_cambio','monedas','comprobante_fiscal_emitido','comprobante_electronico','configuracion_ecf',
 'fiscal_607_politica','empresas'] LOOP
 IF to_regclass(tabla) IS NOT NULL THEN
 EXECUTE format('CREATE TRIGGER trg_revision_607 AFTER INSERT OR UPDATE OR DELETE ON %I FOR EACH ROW EXECUTE FUNCTION revisar_fuentes_607()',tabla);
 END IF;
 END LOOP;
END $$;
INSERT INTO permisos(codigo,nombre,descripcion,modulo,recurso,accion) VALUES
 ('fiscal_607.ver','Consultar 607','Consultar ventas, ocurrencias y resumen fiscal','FISCAL','fiscal_607','ver'),
 ('fiscal_607.validar','Validar 607','Crear datasets fiscales versionados','FISCAL','fiscal_607','validar'),
 ('fiscal_607.generar','Generar 607','Generar y conservar salidas fiscales validadas','FISCAL','fiscal_607','generar'),
 ('fiscal_607.descargar_historial','Descargar historial 607','Recuperar el TXT original de generaciones anteriores','FISCAL','fiscal_607','descargar_historial'),
 ('fiscal_607.configurar','Configurar aplicabilidad 607','Registrar politicas fiscales historicas por periodo','FISCAL','fiscal_607','configurar')
 ON CONFLICT(codigo) DO NOTHING;
INSERT INTO rol_permisos(empresa_id,rol_id,permiso_id)
 SELECT r.empresa_id,r.id,p.id FROM roles r JOIN empresas e ON e.id=r.empresa_id CROSS JOIN permisos p
 WHERE upper(e.codigo)='DEMO' AND upper(r.codigo)='ADMINISTRADOR' AND p.recurso='fiscal_607'
 ON CONFLICT(rol_id,permiso_id) DO NOTHING;
INSERT INTO empresa_modulos(tenant_id,empresa_id,module_key,enabled) SELECT tenant_id,id,'FISCAL',true FROM empresas WHERE upper(codigo)='DEMO'
 ON CONFLICT(empresa_id,module_key) DO UPDATE SET enabled=true;

-- Explicit tax semantics: percentage alone is not an ITBIS classification.
CREATE TABLE fiscal_607_impuesto (
 id UUID PRIMARY KEY,tenant_id UUID NOT NULL,empresa_id UUID NOT NULL,impuesto_id UUID NOT NULL,
 desde DATE NOT NULL,hasta DATE,clasificacion VARCHAR(15) NOT NULL CHECK(clasificacion IN ('ITBIS','ISC','OTROS','PROPINA')),
 creada_por UUID NOT NULL,creada_en TIMESTAMPTZ NOT NULL DEFAULT current_timestamp,
 CHECK(hasta IS NULL OR hasta>=desde),UNIQUE(tenant_id,empresa_id,impuesto_id,desde),
 FOREIGN KEY(tenant_id,empresa_id) REFERENCES empresas(tenant_id,id),
 FOREIGN KEY(empresa_id,impuesto_id) REFERENCES impuestos(empresa_id,id)
);
CREATE TRIGGER trg_607_impuesto_inmutable BEFORE UPDATE OR DELETE ON fiscal_607_impuesto FOR EACH ROW EXECUTE FUNCTION proteger_historial_607();
CREATE TRIGGER trg_revision_607 AFTER INSERT ON fiscal_607_impuesto FOR EACH ROW EXECUTE FUNCTION revisar_fuentes_607();
ALTER TABLE sales_invoice ADD COLUMN fiscal_607_currency_snapshot JSONB;
ALTER TABLE sales_return ADD COLUMN fiscal_607_currency_snapshot JSONB;
ALTER TABLE sales_debit_note ADD COLUMN fiscal_607_currency_snapshot JSONB;
CREATE FUNCTION capturar_moneda_607() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE f DATE;base UUID;dop UUID;codigo_base TEXT;tipo_id TEXT;r_base NUMERIC;r_fiscal NUMERIC;
BEGIN
 IF TG_OP='UPDATE' AND OLD.fiscal_607_currency_snapshot IS NOT NULL AND NEW.fiscal_607_currency_snapshot IS DISTINCT FROM OLD.fiscal_607_currency_snapshot THEN
 RAISE EXCEPTION 'La conversion historica del documento es inmutable'; END IF;
 IF NEW.status<>'CONFIRMED' OR NEW.fiscal_607_currency_snapshot IS NOT NULL OR TG_OP='UPDATE' AND OLD.status='CONFIRMED' THEN RETURN NEW; END IF;
 f:=CASE TG_TABLE_NAME WHEN 'sales_invoice' THEN (to_jsonb(NEW)->>'invoice_date')::date WHEN 'sales_debit_note' THEN (to_jsonb(NEW)->>'issue_date')::date ELSE (NEW.confirmed_at AT TIME ZONE 'America/Santo_Domingo')::date END;
 SELECT id,codigo_iso INTO base,codigo_base FROM monedas WHERE tenant_id=NEW.tenant_id AND empresa_id=NEW.empresa_id AND moneda_base;
 SELECT id INTO dop FROM monedas WHERE tenant_id=NEW.tenant_id AND empresa_id=NEW.empresa_id AND codigo_iso='DOP' LIMIT 1;
 IF NEW.currency_id=base THEN r_base:=1; ELSE
 SELECT CASE WHEN moneda_origen_id=NEW.currency_id THEN tasa ELSE 1/tasa END INTO r_base FROM tasas_cambio
 WHERE tenant_id=NEW.tenant_id AND empresa_id=NEW.empresa_id AND fecha=f AND activo AND tasa>0
 AND ((moneda_origen_id=NEW.currency_id AND moneda_destino_id=base) OR (moneda_destino_id=NEW.currency_id AND moneda_origen_id=base))
 ORDER BY (moneda_origen_id=NEW.currency_id) DESC LIMIT 1; END IF;
 IF NEW.currency_id=dop THEN r_fiscal:=1; ELSE
 SELECT CASE WHEN moneda_origen_id=NEW.currency_id THEN tasa ELSE 1/tasa END INTO r_fiscal FROM tasas_cambio
 WHERE tenant_id=NEW.tenant_id AND empresa_id=NEW.empresa_id AND fecha=f AND activo AND tasa>0
 AND ((moneda_origen_id=NEW.currency_id AND moneda_destino_id=dop) OR (moneda_destino_id=NEW.currency_id AND moneda_origen_id=dop))
 ORDER BY (moneda_origen_id=NEW.currency_id) DESC LIMIT 1; END IF;
 SELECT identification_type INTO tipo_id FROM customer WHERE tenant_id=NEW.tenant_id AND empresa_id=NEW.empresa_id AND id=NEW.customer_id;
 NEW.fiscal_607_currency_snapshot:=jsonb_build_object('identificationType',tipo_id,'baseCurrency',codigo_base,'baseRate',r_base,'fiscalRate',r_fiscal,'rateDate',f,'rateSource','TASAS_CAMBIO_DOCUMENTO');RETURN NEW;
END $$;
CREATE TRIGGER trg_moneda_607 BEFORE INSERT OR UPDATE ON sales_invoice FOR EACH ROW EXECUTE FUNCTION capturar_moneda_607();
CREATE TRIGGER trg_moneda_607 BEFORE INSERT OR UPDATE ON sales_return FOR EACH ROW EXECUTE FUNCTION capturar_moneda_607();
CREATE TRIGGER trg_moneda_607 BEFORE INSERT OR UPDATE ON sales_debit_note FOR EACH ROW EXECUTE FUNCTION capturar_moneda_607();

-- Populated only by a reviewed release migration after real DGII prevalidation; no approval is fabricated here.
CREATE TABLE fiscal_607_certificacion (
 format_version VARCHAR(60) NOT NULL,rule_version VARCHAR(60) NOT NULL,prevalidador VARCHAR(150) NOT NULL,
 validada_en TIMESTAMPTZ NOT NULL,evidencia_sha256 VARCHAR(64) NOT NULL CHECK(evidencia_sha256 ~ '^[0-9a-f]{64}$'),
 evidencia TEXT NOT NULL,PRIMARY KEY(format_version,rule_version)
);
CREATE TRIGGER trg_607_certificacion_inmutable BEFORE UPDATE OR DELETE ON fiscal_607_certificacion FOR EACH ROW EXECUTE FUNCTION proteger_historial_607();
