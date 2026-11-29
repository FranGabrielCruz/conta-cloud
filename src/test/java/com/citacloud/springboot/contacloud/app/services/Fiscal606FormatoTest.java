package com.citacloud.springboot.contacloud.app.services;
import com.citacloud.springboot.contacloud.app.dto.Fiscal606Dto.*;
import java.util.*;import java.math.BigDecimal;import java.time.*;import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;import static org.assertj.core.api.Assertions.*;
class Fiscal606FormatoTest {
 private final Fiscal606Formato formato=new Fiscal606Formato();private final YearMonth mes=YearMonth.of(2026,11);
 private Origen origen(boolean snapshot,String ncf,BigDecimal bienes){return new Origen(UUID.randomUUID(),UUID.randomUUID(),UUID.randomUUID(),"COMPRAS","COMPRA","FP-1","101010101","Proveedor histórico",ncf,null,mes.atDay(5),null,bienes,BigDecimal.ZERO,new BigDecimal("1800"),new BigDecimal("11800"),BigDecimal.ZERO,BigDecimal.ZERO,"09","ITBIS","ADELANTAR","04",snapshot,true,false,null,false);}
 @Test void archivoTieneEncabezadoY23CamposEnOrdenSinSeparadoresMonetarios(){var r=formato.validar(origen(true,"B0100000001",new BigDecimal("10000")),mes);assertThat(r.estado()).isNotEqualTo(Estado.ERROR);var lineas=new String(formato.generar("101010101",mes,List.of(r)),StandardCharsets.US_ASCII).split("\r\n");assertThat(lineas[0]).isEqualTo("606|101010101|202611|1");var campos=lineas[1].split("\\|",-1);assertThat(campos).hasSize(23);assertThat(campos[5]).isEqualTo("20261105");assertThat(campos[8]).isEqualTo("10000.00");assertThat(campos[10]).isEqualTo("1800.00");assertThat(campos[22]).isEqualTo("04");}
 @Test void historicoSinSnapshotBloqueaGeneracion(){var r=formato.validar(origen(false,"B0100000001",new BigDecimal("10000")),mes);assertThat(r.incidencias()).anyMatch(i->i.codigo().equals("SNAPSHOT_FALTANTE"));assertThatThrownBy(()->formato.generar("101010101",mes,List.of(r))).isInstanceOf(ReglaNegocioException.class);}
 @Test void datosInvalidosNoProducenArchivo(){var r=formato.validar(origen(true,"B01|0000",new BigDecimal("9000")),mes);assertThat(r.incidencias()).extracting(Incidencia::codigo).contains("NCF_INVALIDO","IMPORTES_INCOHERENTES");assertThatThrownBy(()->formato.generar("101010101",mes,List.of(r))).isInstanceOf(ReglaNegocioException.class);}
 @Test void impuestoSinClasificarSeMuestraPendienteYBloqueaArchivo(){
  var o=new Origen(UUID.randomUUID(),UUID.randomUUID(),UUID.randomUUID(),"COMPRAS","COMPRA","FP-2",null,null,"B0100000002",null,mes.atDay(5),null,null,null,new BigDecimal("1800"),new BigDecimal("11800"),BigDecimal.ZERO,BigDecimal.ZERO,null,null,null,"04",false,true,false,null,false);
  var r=formato.validar(o,mes);assertThat(r.itbis()).isNull();assertThat(r.estado()).isEqualTo(Estado.ERROR);assertThatThrownBy(()->formato.generar("101010101",mes,List.of(r))).isInstanceOf(ReglaNegocioException.class);
 }
 @Test void noGeneraVacioNiPeriodosNoSoportados(){assertThatThrownBy(()->formato.generar("101010101",mes,List.of())).isInstanceOf(ReglaNegocioException.class);assertThatThrownBy(()->formato.vigencia(YearMonth.of(2018,4))).isInstanceOf(ReglaNegocioException.class);}
}
