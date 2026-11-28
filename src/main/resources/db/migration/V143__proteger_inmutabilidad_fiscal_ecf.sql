CREATE FUNCTION proteger_identidad_ecf() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
 IF ROW(NEW.tenant_id,NEW.empresa_id,NEW.ambiente,NEW.source_module,NEW.source_type,NEW.source_id,NEW.source_number,
        NEW.fiscal_type,NEW.fecha,NEW.currency_code,NEW.subtotal,NEW.impuesto,NEW.total,NEW.receptor,NEW.receptor_identificacion,NEW.snapshot)
    IS DISTINCT FROM
    ROW(OLD.tenant_id,OLD.empresa_id,OLD.ambiente,OLD.source_module,OLD.source_type,OLD.source_id,OLD.source_number,
        OLD.fiscal_type,OLD.fecha,OLD.currency_code,OLD.subtotal,OLD.impuesto,OLD.total,OLD.receptor,OLD.receptor_identificacion,OLD.snapshot)
 THEN RAISE EXCEPTION 'El contenido fiscal del e-CF es inmutable'; END IF;
 IF OLD.encf IS NOT NULL AND ROW(NEW.encf,NEW.comprobante_id,NEW.secuencia_id) IS DISTINCT FROM ROW(OLD.encf,OLD.comprobante_id,OLD.secuencia_id)
 THEN RAISE EXCEPTION 'El e-NCF asignado es inmutable'; END IF;
 IF OLD.dgii_status IN ('ACCEPTED','CONDITIONALLY_ACCEPTED','REJECTED') AND
    ROW(NEW.dgii_status,NEW.processing_status,NEW.track_id,NEW.response_code,NEW.response_message)
    IS DISTINCT FROM ROW(OLD.dgii_status,OLD.processing_status,OLD.track_id,OLD.response_code,OLD.response_message)
 THEN RAISE EXCEPTION 'La respuesta fiscal final no puede alterarse'; END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER trg_inmutabilidad_ecf BEFORE UPDATE ON comprobante_electronico FOR EACH ROW EXECUTE FUNCTION proteger_identidad_ecf();

CREATE FUNCTION proteger_xml_enviado_ecf() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
 IF OLD.tipo IN ('XML','XML_FIRMADO') AND NEW.contenido IS DISTINCT FROM OLD.contenido AND EXISTS(
  SELECT 1 FROM comprobante_electronico d WHERE d.tenant_id=OLD.tenant_id AND d.empresa_id=OLD.empresa_id AND d.id=OLD.documento_id AND d.send_started_at IS NOT NULL)
 THEN RAISE EXCEPTION 'El XML de un intento fiscal enviado no puede reemplazarse'; END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER trg_xml_ecf_enviado BEFORE UPDATE ON ecf_artefacto FOR EACH ROW EXECUTE FUNCTION proteger_xml_enviado_ecf();
