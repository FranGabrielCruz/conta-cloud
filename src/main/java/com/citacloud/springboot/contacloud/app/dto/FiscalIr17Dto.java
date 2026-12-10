package com.citacloud.springboot.contacloud.app.dto;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

/** Delivery one: observed evidence, never a definitive tax liquidation. */
public final class FiscalIr17Dto {
    private FiscalIr17Dto() {}
    public record Incidencia(String codigo, String mensaje, String severidad,
                             boolean bloqueaPreparacion, String accion) {}
    public record Cobertura(String fuente, String estado, String causa, Boolean obligatoria,
                             LocalDate desde, LocalDate hasta, String extractor, String responsable) {}
    public record Concepto(String codigo, String etiqueta, BigDecimal valor, String moneda) {}
    public record Contexto(YearMonth periodo, String estado, String mensaje,
                           boolean puedePreparar, List<Incidencia> incidencias,
                           List<Cobertura> cobertura, List<Concepto> retenciones,
                           List<Concepto> retribuciones, String alcance, String obligacion,
                           String soporteEscenario, String estadoR9c, String validacion) {}
    public record Snapshot(UUID id, YearMonth periodo, long version, String revision,
                           OffsetDateTime corte, UUID autor, String nombreAutor, String traceId, Contexto contexto) {}
    public record Hecho(UUID id, String origen, UUID origenId, String numero, String evento,
                         LocalDate fecha, String moneda, BigDecimal base, BigDecimal impuestos,
                         BigDecimal importe, String estado, UUID relacionado, String evidencia) {}
    public record Grupo(String origen, String evento, String moneda, String estado, String concepto, long hechos,
                        BigDecimal base, BigDecimal impuestos, BigDecimal importe) {}
    public record Pagina<T>(List<T> registros, long total, int pagina, int tamano) {
        public Pagina(List<T> registros,long total,int pagina){this(registros,total,pagina,10);}
    }
    public record Capacidades(boolean puedeVer, boolean puedeVistaPrevia, boolean puedeValidar, boolean puedePreparar) {}
    public record Consulta(Snapshot snapshot, boolean obsoleto, List<Grupo> observados,
                           Pagina<Hecho> hechos, Capacidades capacidades) {}
    public record Solicitud(YearMonth periodo, UUID snapshotId, String revisionEsperada,
                            UUID claveIdempotencia) {}
}
