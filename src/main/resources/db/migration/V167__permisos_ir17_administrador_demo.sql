-- Normal role permissions only. Capabilities remain blocked by the backend release gate.
INSERT INTO rol_permisos(empresa_id,rol_id,permiso_id)
SELECT r.empresa_id,r.id,p.id FROM roles r JOIN empresas e ON e.id=r.empresa_id
CROSS JOIN permisos p
WHERE e.codigo='DEMO' AND upper(r.codigo)='ADMINISTRADOR'
AND p.codigo IN ('fiscal_ir17.ver','fiscal_ir17.preview','fiscal_ir17.validar','fiscal_ir17.preparar')
ON CONFLICT(rol_id,permiso_id) DO NOTHING;
