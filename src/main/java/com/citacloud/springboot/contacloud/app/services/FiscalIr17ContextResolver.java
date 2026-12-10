package com.citacloud.springboot.contacloud.app.services;

import com.citacloud.springboot.contacloud.app.dto.FiscalIr17Dto.*;
import com.citacloud.springboot.contacloud.app.dto.Fiscal607ContextDto.CompanyFacts;
import java.time.*;
import java.util.*;

/** Consultation does not establish eligibility, tax liability or an approved form version. */
public final class FiscalIr17ContextResolver {
    public static final String VERSION="IR17-CONSULTA-1";
    public static final String ALCANCE="Consulta parcial de hechos históricos. Sin liquidación definitiva. No enviada a la DGII.";
    public Contexto resolver(YearMonth period,CompanyFacts facts,Map<String,Long> signals) {
        var issues=new ArrayList<Incidencia>();
        if(facts.fiscalId()==null||facts.fiscalId().isBlank()) issues.add(missing("COMPANY_FISCAL_ID_MISSING","la identificación fiscal",period));
        if(facts.history().stream().noneMatch(f->!f.effectiveFrom().isAfter(period.atDay(1))))
            issues.add(missing("COMPANY_FISCAL_STATUS_MISSING","la situación fiscal",period));
        if(facts.history().stream().anyMatch(f->f.effectiveFrom().isAfter(period.atDay(1))&&!f.effectiveFrom().isAfter(period.atEndOfMonth())))
            issues.add(issue("INTRAPERIOD_TRANSITION_UNVERIFIED","La transición fiscal dentro del período necesita una regla de atribución verificada."));
        addSignal(issues,signals,"SIN_FECHA_FISCAL","RETENTION_DATE_UNVERIFIED","retenciones sin fecha fiscal; su fecha de registro no acredita reconocimiento tributario");
        addSignal(issues,signals,"CANDIDATOS_SIN_ISR","ORIGIN_ELIGIBILITY_REVIEW","operaciones de compras o pagos sin ISR practicado vinculado. Revisar exigibilidad en el origen; no se presume una omisión confirmada");
        addSignal(issues,signals,"EXTERIOR","FOREIGN_TREATMENT_UNVERIFIED","pagos al exterior observados. Falta verificar obligación, convenio, residencia y evidencia; no se trasladan como total del IR-17");
        issues.add(new Incidencia("IR17_PROFILE_NOT_RELEASED","Consulta disponible. Faltan el contrato de casillas, la cobertura y la revisión fiscal del perfil para calcular o preparar IR-17.","WARNING",true,null));
        var coverage=List.of(
            coverage(period,"Retenciones y reversos","Se conservan importes históricos, impuesto, dirección y reversos. Elegibilidad, fechas y constancias pendientes de cotejo."),
            coverage(period,"Compras, CxP y pagos parciales","Se observan documentos, pagos y asignaciones incluso sin retención. No hay matriz aprobada para determinar retenciones esperadas."),
            coverage(period,"Acreditaciones y ajustes","No existe una fuente de acreditaciones fiscales verificada; registrar una factura no acredita por sí solo ese evento."),
            coverage(period,"Exterior y R9C","Hechos 609 y pagos observados no resuelven residencia histórica, convenio ni tratamiento R9C sin rentas."),
            coverage(period,"Nómina, beneficios y activos","Sin fuente aprobada de asignación y valoración de beneficios. Gastos y activos no equivalen a base fiscal. No se accede a datos personales de nómina."),
            coverage(period,"Moneda y tipo de cambio fiscal","Importes agrupados en su moneda de origen. No se aplica una tasa actual ni se suman monedas distintas."),
            coverage(period,"Conciliación 606/609, contabilidad y OFV","Referencias locales conservadas; no constituyen conciliación por universo ni evidencia de presentación. Falta expediente OFV."),
            coverage(period,"Obligación, cobertura y cierre","Obligación histórica y corte completo pendientes. Una consulta vacía no prueba ausencia de obligación."));
        return new Contexto(period,"CONFIGURACION_FISCAL".equals(issues.getFirst().accion())?"CONFIGURACION_REQUERIDA":"CONSULTA_INCOMPLETA",
            issues.getFirst().mensaje(),false,List.copyOf(issues),coverage,
            List.of(concept("ISR_LOCAL","ISR local"),concept("ISR_EXTERIOR","ISR de exterior")),
            List.of(concept("IMPUESTO_SUSTITUTIVO","Impuesto por retribuciones"),concept("TOTAL_DETERMINADO","Total determinado")),
            ALCANCE,"PENDIENTE","NO_LIBERADO","PENDIENTE_VERIFICACION","NO_VALIDADA");
    }
    private static Incidencia missing(String code,String field,YearMonth p){return new Incidencia(code,"Falta "+field+" vigente para "+p.format(java.time.format.DateTimeFormatter.ofPattern("MM/yyyy"))+".","ERROR",true,"CONFIGURACION_FISCAL");}
    private static Incidencia issue(String code,String message){return new Incidencia(code,message,"ERROR",true,null);}
    private static void addSignal(List<Incidencia> issues,Map<String,Long> signals,String key,String code,String message){long count=signals.getOrDefault(key,0L);if(count>0)issues.add(issue(code,"Se observaron "+count+" "+message+"."));}
    private static Cobertura coverage(YearMonth p,String source,String reason){return new Cobertura(source,"INCOMPLETA",reason,null,p.atDay(1),p.atEndOfMonth(),VERSION,"Responsable fiscal de la empresa");}
    private static Concepto concept(String code,String label){return new Concepto(code,label,null,null);}
}
