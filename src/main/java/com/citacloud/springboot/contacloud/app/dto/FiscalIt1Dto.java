package com.citacloud.springboot.contacloud.app.dto;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

/** Delivery one: observed evidence, never a definitive tax liquidation. */
public final class FiscalIt1Dto {
    private FiscalIt1Dto() {}
    public record Incidencia(String codigo, String mensaje, String severidad,
                             boolean bloqueaPreparacion, String accion) {}
    public record Cobertura(String fuente, String estado, String causa) {}
    public record Concepto(String codigo, String etiqueta, BigDecimal valor, String moneda) {}
    public record Contexto(YearMonth periodo, String estado, String mensaje,
                           boolean puedePreparar, List<Incidencia> incidencias,
                           List<Cobertura> cobertura, List<Concepto> liquidacionPropia,
                           List<Concepto> agente, String alcance) {}
    public record Snapshot(UUID id, YearMonth periodo, long version, String revision,
                           OffsetDateTime corte, UUID autor, String nombreAutor, String traceId, Contexto contexto) {}
    public record Hecho(UUID id, String origen, UUID origenId, String numero, String evento,
                         LocalDate fecha, String moneda, BigDecimal base, BigDecimal impuestos,
                         BigDecimal importe, String estado, UUID relacionado, String evidencia) {}
    public record Grupo(String origen, String evento, String moneda, String estado, long hechos,
                        BigDecimal base, BigDecimal impuestos, BigDecimal importe) {}
    public record Pagina<T>(List<T> registros, long total, int pagina) {}
    public record Consulta(Snapshot snapshot, boolean obsoleto, List<Grupo> observados,
                           Pagina<Hecho> hechos) {}
    public record Solicitud(YearMonth periodo, UUID snapshotId, String revisionEsperada,
                            UUID claveIdempotencia) {}
}
