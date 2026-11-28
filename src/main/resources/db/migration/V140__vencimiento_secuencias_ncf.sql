-- Conserva rangos, contadores y relaciones existentes. Sin vencimiento por defecto.
ALTER TABLE secuencias ADD COLUMN fecha_vencimiento DATE;
