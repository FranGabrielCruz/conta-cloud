ALTER TABLE fiscal_it1_snapshot ADD COLUMN sellado BOOLEAN NOT NULL DEFAULT FALSE;
DROP TRIGGER trg_it1_snapshot_inmutable ON fiscal_it1_snapshot;
UPDATE fiscal_it1_snapshot SET sellado=TRUE;
CREATE FUNCTION fiscal_it1_sellar_snapshot() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
 IF TG_OP='UPDATE' AND NOT OLD.sellado AND NEW.sellado
 AND (to_jsonb(NEW)-'sellado') IS NOT DISTINCT FROM (to_jsonb(OLD)-'sellado') THEN RETURN NEW; END IF;
 RAISE EXCEPTION 'La consulta histórica IT-1 es inmutable';
END $$;
CREATE TRIGGER trg_it1_snapshot_inmutable BEFORE UPDATE OR DELETE ON fiscal_it1_snapshot FOR EACH ROW EXECUTE FUNCTION fiscal_it1_sellar_snapshot();
CREATE FUNCTION fiscal_it1_insertar_hecho() RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE cerrado BOOLEAN;
BEGIN
 SELECT sellado INTO cerrado FROM fiscal_it1_snapshot
 WHERE tenant_id=NEW.tenant_id AND empresa_id=NEW.empresa_id AND id=NEW.snapshot_id FOR SHARE;
 IF cerrado IS DISTINCT FROM FALSE THEN RAISE EXCEPTION 'La consulta IT-1 no admite nuevos hechos'; END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER trg_it1_insertar_hecho BEFORE INSERT ON fiscal_it1_hecho FOR EACH ROW EXECUTE FUNCTION fiscal_it1_insertar_hecho();
