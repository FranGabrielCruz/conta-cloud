CREATE UNIQUE INDEX uk_secuencia_ecf_scope ON secuencias(tenant_id,empresa_id,id);
CREATE UNIQUE INDEX uk_comprobante_ecf_scope ON tipos_comprobantes_fiscales(tenant_id,empresa_id,id);
CREATE TABLE configuracion_ecf (
 tenant_id UUID NOT NULL, empresa_id UUID NOT NULL,
 habilitada BOOLEAN NOT NULL DEFAULT FALSE,
 ambiente VARCHAR(20) NOT NULL DEFAULT 'CERTIFICACION' CHECK(ambiente IN ('CERTIFICACION','PRODUCCION')),
 rnc VARCHAR(11), secreto_ref VARCHAR(80),
 actualizado_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
 PRIMARY KEY(tenant_id,empresa_id), FOREIGN KEY(tenant_id,empresa_id) REFERENCES empresas(tenant_id,id)
);
CREATE TABLE comprobante_electronico (
 id UUID PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id UUID NOT NULL, empresa_id UUID NOT NULL,
 ambiente VARCHAR(20) NOT NULL CHECK(ambiente IN ('CERTIFICACION','PRODUCCION')),
 source_module VARCHAR(30) NOT NULL, source_type VARCHAR(30) NOT NULL, source_id UUID NOT NULL, source_number VARCHAR(40) NOT NULL,
 fiscal_type VARCHAR(3) NOT NULL CHECK(fiscal_type IN ('E31','E32','E33','E34','E41','E43','E44','E45','E46','E47')),
 comprobante_id UUID, secuencia_id UUID, encf VARCHAR(13), fecha DATE NOT NULL,
 currency_code VARCHAR(3) NOT NULL, subtotal NUMERIC(19,4) NOT NULL, impuesto NUMERIC(19,4) NOT NULL, total NUMERIC(19,4) NOT NULL,
 receptor VARCHAR(180) NOT NULL, receptor_identificacion VARCHAR(50), receptor_tipo VARCHAR(30),
 snapshot JSONB NOT NULL,
 processing_status VARCHAR(25) NOT NULL DEFAULT 'PENDING' CHECK(processing_status IN ('PENDING','GENERATED','SIGNED','SENDING','SENT','PROCESSING','COMPLETED','TECHNICAL_ERROR')),
 dgii_status VARCHAR(25) CHECK(dgii_status IN ('PROCESSING','ACCEPTED','CONDITIONALLY_ACCEPTED','REJECTED')),
 track_id VARCHAR(200), generated_at TIMESTAMPTZ, signed_at TIMESTAMPTZ, sent_at TIMESTAMPTZ,
 checked_at TIMESTAMPTZ, responded_at TIMESTAMPTZ, response_code VARCHAR(80), response_message VARCHAR(1000),
 attempt_count INT NOT NULL DEFAULT 0, last_attempt_at TIMESTAMPTZ, next_retry_at TIMESTAMPTZ,
 last_error_code VARCHAR(80), retryable BOOLEAN NOT NULL DEFAULT FALSE,
 acuse_estado VARCHAR(40), acuse_fecha TIMESTAMPTZ, comercial_estado VARCHAR(40), comercial_fecha TIMESTAMPTZ,
 creado_por UUID NOT NULL, trace_id VARCHAR(64) NOT NULL,
 creado_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP, actualizado_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
 UNIQUE(tenant_id,empresa_id,id), UNIQUE(tenant_id,empresa_id,ambiente,source_type,source_id),
 UNIQUE(tenant_id,empresa_id,ambiente,encf),
 CHECK(encf IS NULL OR encf ~ '^E(31|32|33|34|41|43|44|45|46|47)[0-9]{10}$'),
 FOREIGN KEY(tenant_id,empresa_id) REFERENCES empresas(tenant_id,id),
 FOREIGN KEY(tenant_id,empresa_id,comprobante_id) REFERENCES tipos_comprobantes_fiscales(tenant_id,empresa_id,id),
 FOREIGN KEY(tenant_id,empresa_id,secuencia_id) REFERENCES secuencias(tenant_id,empresa_id,id)
);
CREATE INDEX idx_ecf_fecha ON comprobante_electronico(tenant_id,empresa_id,ambiente,fecha DESC,id);
CREATE INDEX idx_ecf_estado ON comprobante_electronico(tenant_id,empresa_id,ambiente,dgii_status,fecha);
CREATE INDEX idx_ecf_track ON comprobante_electronico(tenant_id,empresa_id,ambiente,track_id) WHERE track_id IS NOT NULL;
CREATE TABLE ecf_artefacto (
 tenant_id UUID NOT NULL, empresa_id UUID NOT NULL, documento_id UUID NOT NULL,
 tipo VARCHAR(30) NOT NULL CHECK(tipo IN ('XML','XML_FIRMADO','PDF','RESPUESTA','ACUSE','COMERCIAL')),
 contenido BYTEA NOT NULL CHECK(octet_length(contenido)<=10485760),
 sha256 VARCHAR(64) NOT NULL, creado_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
 PRIMARY KEY(tenant_id,empresa_id,documento_id,tipo),
 FOREIGN KEY(tenant_id,empresa_id,documento_id) REFERENCES comprobante_electronico(tenant_id,empresa_id,id)
);
CREATE TABLE ecf_traza (
 id UUID PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id UUID NOT NULL, empresa_id UUID NOT NULL, documento_id UUID NOT NULL,
 evento VARCHAR(80) NOT NULL, mensaje VARCHAR(1000) NOT NULL, trace_id VARCHAR(64) NOT NULL, fecha TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
 FOREIGN KEY(tenant_id,empresa_id,documento_id) REFERENCES comprobante_electronico(tenant_id,empresa_id,id)
);
CREATE INDEX idx_ecf_traza_documento ON ecf_traza(tenant_id,empresa_id,documento_id,fecha);
CREATE TABLE ecf_outbox (
 documento_id UUID PRIMARY KEY, tenant_id UUID NOT NULL, empresa_id UUID NOT NULL,
 disponible_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP, lease_id UUID, lease_hasta TIMESTAMPTZ,
 modo VARCHAR(15) NOT NULL DEFAULT 'EMITIR' CHECK(modo IN ('EMITIR','CONSULTAR')),
 FOREIGN KEY(tenant_id,empresa_id,documento_id) REFERENCES comprobante_electronico(tenant_id,empresa_id,id)
);
CREATE INDEX idx_ecf_outbox_disponible ON ecf_outbox(disponible_en,lease_hasta);

INSERT INTO permisos(codigo,nombre,descripcion,modulo,recurso,accion) VALUES
 ('fiscal_ecf.reintentar','Reintentar e-CF','Programar reintentos técnicos autorizados','FISCAL','fiscal_ecf','reintentar'),
 ('fiscal_ecf.xml','Consultar XML e-CF','Consultar XML fiscal de la empresa','FISCAL','fiscal_ecf','xml'),
 ('fiscal_ecf.pdf','Ver PDF e-CF','Consultar representación impresa del e-CF','FISCAL','fiscal_ecf','pdf'),
 ('fiscal_ecf.configurar','Configurar e-CF','Administrar habilitación y referencia segura de configuración e-CF','FISCAL','fiscal_ecf','configurar')
ON CONFLICT(codigo) DO NOTHING;
INSERT INTO rol_permisos(empresa_id,rol_id,permiso_id)
SELECT r.empresa_id,r.id,p.id FROM roles r JOIN empresas e ON e.id=r.empresa_id CROSS JOIN permisos p
WHERE upper(e.codigo)='DEMO' AND upper(r.codigo)='ADMINISTRADOR' AND p.recurso='fiscal_ecf'
ON CONFLICT(rol_id,permiso_id) DO NOTHING;
INSERT INTO empresa_modulos(tenant_id,empresa_id,module_key,enabled)
SELECT tenant_id,id,'FISCAL',TRUE FROM empresas WHERE upper(codigo)='DEMO'
ON CONFLICT(empresa_id,module_key) DO UPDATE SET enabled=TRUE;
