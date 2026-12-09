INSERT INTO permisos(codigo,nombre,descripcion,modulo,recurso,accion) VALUES
 ('configuracion_fiscal.ver','Ver configuración fiscal','Consultar datos fiscales empresariales e historial','CONFIGURACION','configuracion_fiscal','ver'),
 ('configuracion_fiscal.editar','Editar configuración fiscal','Actualizar datos fiscales empresariales con control de concurrencia','CONFIGURACION','configuracion_fiscal','editar') ON CONFLICT(codigo) DO NOTHING;
INSERT INTO rol_permisos(empresa_id,rol_id,permiso_id)
 SELECT DISTINCT rp.empresa_id,rp.rol_id,nueva.id FROM rol_permisos rp JOIN permisos anterior ON anterior.id=rp.permiso_id
 CROSS JOIN permisos nueva WHERE nueva.codigo='configuracion_fiscal.ver' AND anterior.codigo IN ('EMPRESA_VER','EMPRESA_EDITAR')
 ON CONFLICT(rol_id,permiso_id) DO NOTHING;
INSERT INTO rol_permisos(empresa_id,rol_id,permiso_id)
 SELECT DISTINCT rp.empresa_id,rp.rol_id,nueva.id FROM rol_permisos rp JOIN permisos anterior ON anterior.id=rp.permiso_id
 CROSS JOIN permisos nueva WHERE nueva.codigo='configuracion_fiscal.editar' AND anterior.codigo='EMPRESA_EDITAR'
 ON CONFLICT(rol_id,permiso_id) DO NOTHING;
