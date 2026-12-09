-- V157 was already applied locally: retain it and audit correction of its locale-dependent timestamp.
-- Neither official evidence, hashes, rules nor original TXT bytes change.
CREATE TABLE fiscal_607_certificacion_fecha_auditoria (
 format_version VARCHAR(60) NOT NULL,rule_version VARCHAR(60) NOT NULL,
 fecha_anterior TIMESTAMPTZ NOT NULL,fecha_corregida TIMESTAMPTZ NOT NULL,
 evidencia_sha256 VARCHAR(64) NOT NULL,motivo TEXT NOT NULL,corregida_en TIMESTAMPTZ NOT NULL DEFAULT current_timestamp,
 PRIMARY KEY(format_version,rule_version),
 FOREIGN KEY(format_version,rule_version) REFERENCES fiscal_607_certificacion(format_version,rule_version)
);
INSERT INTO fiscal_607_certificacion_fecha_auditoria(format_version,rule_version,fecha_anterior,fecha_corregida,evidencia_sha256,motivo)
 SELECT format_version,rule_version,validada_en,TIMESTAMPTZ '2026-12-09T01:19:22.0739503+00:00',evidencia_sha256,
 'Correccion de serializacion cultural en V157: checkedAtUtc se conserva literalmente en docs/evidence/fiscal607/result.json. No altera evidencia ni autorizacion de reglas.'
 FROM fiscal_607_certificacion WHERE format_version='DGII-607-2018-NG05-2019'
 AND rule_version IN ('DGII-607-2018-05','DGII-607-2018-07') AND evidencia_sha256='167981115b09cff0d0bff7d8f12b5dbd3da294cd9fd1cc95b1666453226efe5a';
-- Controlled one-time schema migration; preserve the original value above and restore immutability immediately.
DROP TRIGGER trg_607_certificacion_inmutable ON fiscal_607_certificacion;
UPDATE fiscal_607_certificacion c SET validada_en=a.fecha_corregida
 FROM fiscal_607_certificacion_fecha_auditoria a
 WHERE a.format_version=c.format_version AND a.rule_version=c.rule_version AND a.evidencia_sha256=c.evidencia_sha256;
CREATE TRIGGER trg_607_certificacion_inmutable BEFORE UPDATE OR DELETE ON fiscal_607_certificacion FOR EACH ROW EXECUTE FUNCTION proteger_historial_607();
CREATE TRIGGER trg_607_fecha_auditoria_inmutable BEFORE UPDATE OR DELETE ON fiscal_607_certificacion_fecha_auditoria FOR EACH ROW EXECUTE FUNCTION proteger_historial_607();
