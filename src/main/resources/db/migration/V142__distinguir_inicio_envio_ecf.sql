-- Un intento iniciado no prueba que DGII haya recibido el documento.
ALTER TABLE comprobante_electronico ADD COLUMN send_started_at TIMESTAMPTZ;
UPDATE comprobante_electronico SET send_started_at=sent_at WHERE sent_at IS NOT NULL;
