package com.citacloud.springboot.contacloud.app.services;

import com.citacloud.springboot.contacloud.app.dto.FiscalIt1Dto.*;
import com.citacloud.springboot.contacloud.app.dto.Fiscal607ContextDto.CompanyFacts;
import java.time.*;
import java.util.*;

/** Does not inherit applicability from 606/607, regime names or observed turnover. */
public final class FiscalIt1ContextResolver {
    public static final String VERSION = "IT1-CONSULTA-1";
    public static final String ALCANCE = "Consulta de hechos observados. Sin liquidación definitiva. No enviada a la DGII.";
    public Contexto resolver(YearMonth period, CompanyFacts facts) {
        var issues = new ArrayList<Incidencia>();
        if (facts.fiscalId() == null || facts.fiscalId().isBlank())
            issues.add(falta("COMPANY_FISCAL_ID_MISSING", "la identificación fiscal", period));
        var history = facts.history().stream().filter(f -> !f.effectiveFrom().isAfter(period.atEndOfMonth())).toList();
        if (history.isEmpty() || history.stream().noneMatch(f -> !f.effectiveFrom().isAfter(period.atDay(1))))
            issues.add(falta("COMPANY_FISCAL_STATUS_MISSING", "la situación fiscal", period));
        else {
            var current = history.getFirst();
            if (current.electronicIssuer() && current.electronicIssuerSince() == null)
                issues.add(falta("ELECTRONIC_ISSUER_EFFECTIVE_DATE_MISSING", "la fecha de inicio como emisor electrónico", period));
            if (history.stream().anyMatch(f -> f.effectiveFrom().isAfter(period.atDay(1))))
                issues.add(new Incidencia("INTRAPERIOD_TRANSITION_UNVERIFIED", "La transición fiscal dentro del período requiere una regla de atribución verificada.", "ERROR", true, null));
        }
        var coverage = List.of(
            cobertura("Ventas y notas", "Se observan emisiones y estados locales; falta acreditar eventos fiscales y cierre de todos los canales."),
            cobertura("Compras y gastos", "Los impuestos registrados no acreditan por sí solos su deducibilidad ni la cobertura completa."),
            cobertura("Cobros y pagos", "Se conservan los eventos locales separados de las emisiones; no se determina su imputación tributaria."),
            cobertura("Retenciones y reversos", "Falta verificar constancias, elegibilidad y conciliación de eventos."),
            cobertura("Importaciones y aduanas", "No hay una fuente aduanera verificada para este cálculo."),
            cobertura("Saldos y ajustes", "No hay evidencia verificada de declaración anterior, compensaciones o ajustes."),
            cobertura("Evidencia OFV y obligación", "La obligación, actividad y rol de agente requieren evidencia histórica específica de IT-1."));
        if (issues.isEmpty()) issues.add(new Incidencia("IT1_PROFILE_NOT_RELEASED",
            "Consulta disponible. El perfil, las casillas y la cobertura requieren validación fiscal antes de calcular o preparar el IT-1.", "WARNING", true, null));
        // One root-cause incidence, not a second banner/counter for every unverified input.
        var own = List.of(concepto("BASE_GRAVADA", "Base gravada"), concepto("ITBIS_COBRADO", "ITBIS cobrado"),
            concepto("ITBIS_DEDUCIBLE", "ITBIS deducible"), concepto("CREDITOS_SUFRIDOS", "Créditos por retenciones sufridas"),
            concepto("SALDO_ANTERIOR", "Saldo anterior aplicado"), concepto("RESULTADO_PROPIO", "Resultado de liquidación propia"));
        var agent = List.of(concepto("RETENCIONES_PRACTICADAS", "ITBIS practicado o percibido"),
            concepto("PAGOS_AGENTE", "Pagos computables del agente"), concepto("RESULTADO_AGENTE", "Resultado como agente"));
        return new Contexto(period, issues.getFirst().accion() == null ? "CONSULTA_INCOMPLETA" : "CONFIGURACION_REQUERIDA",
            issues.getFirst().mensaje(), false, List.copyOf(issues), coverage, own, agent, ALCANCE);
    }
    private static Incidencia falta(String code, String field, YearMonth p) {
        return new Incidencia(code, "Falta " + field + " vigente para " + p.format(java.time.format.DateTimeFormatter.ofPattern("MM/yyyy")) + ".", "ERROR", true, "CONFIGURACION_FISCAL");
    }
    private static Cobertura cobertura(String label, String reason) { return new Cobertura(label, "INCOMPLETA", reason); }
    private static Concepto concepto(String code, String label) { return new Concepto(code, label, null, null); }
}
