package com.citacloud.springboot.contacloud.app.services;
import com.citacloud.springboot.contacloud.app.dto.Fiscal608Dto.*;
import org.junit.jupiter.api.Test;
import java.time.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import static org.assertj.core.api.Assertions.*;
class Fiscal608FormatoTest {
 private final Fiscal608Formato formato=new Fiscal608Formato();private final YearMonth mes=YearMonth.of(2026,11);
 private Anulacion hecho(String ncf,LocalDate fecha,String motivo,String estado,boolean origen){return new Anulacion(UUID.randomUUID(),UUID.randomUUID(),null,UUID.randomUUID(),ncf,LocalDate.of(2026,10,31),fecha,"Crédito fiscal","B01",Fiscal608Formato.VERSION,motivo,"Corrección de la información",LocalDate.of(2018,5,1),null,"Observación interna que no se exporta","FACTURACIÓN","FACTURA",UUID.randomUUID(),"FAC-25",UUID.randomUUID(),OffsetDateTime.now(),"TRACE-608",estado,origen,false);}
 @Test void generaEncabezadoYDetalleNormativoConFechaDeAnulacion(){var a=hecho("B0100000125",LocalDate.of(2026,11,15),"04","ANULADO",true);var bytes=formato.generar("101010101",mes,List.of(formato.validar(a,mes)));assertThat(new String(bytes,StandardCharsets.US_ASCII)).isEqualTo("608|101010101|202611|1\r\nB0100000125|20261115|04\r\n").doesNotContain("FAC-25","Observación","TRACE-608");}
 @Test void erroresFueraDePaginaVisibleBloqueanTodoElArchivo(){var filas=new ArrayList<Registro>();for(int i=1;i<=15;i++)filas.add(formato.validar(hecho(String.format(Locale.ROOT,"B01%08d",i),LocalDate.of(2026,11,15),i==15?"99":"04","ANULADO",true),mes));assertThat(filas.subList(0,10)).allMatch(r->r.estado()==Estado.VALIDO);assertThatThrownBy(()->formato.generar("101010101",mes,filas)).isInstanceOf(ReglaNegocioException.class).hasMessageContaining("errores");}
 @Test void electronicoNoSeExportaComoNcfTradicional(){var r=formato.validar(hecho("E310000000001",LocalDate.of(2026,11,15),"04","ANULADO",true),mes);assertThat(r.estado()).isEqualTo(Estado.ERROR);assertThat(r.incidencias()).anyMatch(i->i.codigo().equals("NCF_INVALIDO"));}
 @Test void origenActivoFechaIncorrectaYMotivoInvalidoSonBloqueantes(){assertThat(formato.validar(hecho("B0100000125",LocalDate.of(2026,10,30),null,"EMITIDO",false),mes).incidencias()).extracting(Incidencia::codigo).contains("FECHA_INVALIDA","MOTIVO_INVALIDO","ORIGEN_NO_ANULADO");}
 @Test void duplicadosNoSeOcultanYNoSeGeneraTxtVacio(){var r=formato.validar(hecho("B0100000125",LocalDate.of(2026,11,15),"04","ANULADO",true),mes);assertThatThrownBy(()->formato.generar("101010101",mes,List.of(r,r))).isInstanceOf(ReglaNegocioException.class);assertThatThrownBy(()->formato.generar("101010101",mes,List.of())).isInstanceOf(ReglaNegocioException.class).hasMessageContaining("informativa");}
}
