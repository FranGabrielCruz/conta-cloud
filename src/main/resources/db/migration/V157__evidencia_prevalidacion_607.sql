-- Release evidence: actual Java TXT files checked with the unchanged DGII parser 4.0.0.9.
-- 15 positive cases accepted; 2 independent negative controls rejected. No filing performed.
-- Reproduce using docs/evidence/fiscal607/manifest.json and tools/fiscal607/verify-official.ps1.
INSERT INTO fiscal_607_certificacion(format_version,rule_version,prevalidador,validada_en,evidencia_sha256,evidencia) VALUES
 ('DGII-607-2018-NG05-2019','DGII-607-2018-05','DGII.PreValidado 4.0.0.9','12/09/2026 01:19:22','167981115b09cff0d0bff7d8f12b5dbd3da294cd9fd1cc95b1666453226efe5a',
 'docs/evidence/fiscal607/result.json; official executable SHA-256 135dc35d56cc15735fa869947b4d093491c4ca60c4cdf57a4285e029daf9c752; 17 checks passed including May 2018 threshold, July rule, notes, retentions and DOP conversion; technical prevalidation only, not filing or DGII acceptance'),
 ('DGII-607-2018-NG05-2019','DGII-607-2018-07','DGII.PreValidado 4.0.0.9','12/09/2026 01:19:22','167981115b09cff0d0bff7d8f12b5dbd3da294cd9fd1cc95b1666453226efe5a',
 'docs/evidence/fiscal607/result.json; official executable SHA-256 135dc35d56cc15735fa869947b4d093491c4ca60c4cdf57a4285e029daf9c752; 17 checks passed including May 2018 threshold, July rule, notes, retentions and DOP conversion; technical prevalidation only, not filing or DGII acceptance');
