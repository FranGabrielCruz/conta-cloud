package com.citacloud.springboot.contacloud.app.services;
import com.citacloud.springboot.contacloud.app.dto.Fiscal607Dto.*;
import org.junit.jupiter.api.Test;import java.nio.charset.StandardCharsets;import java.util.*;
import static org.assertj.core.api.Assertions.*;import static com.citacloud.springboot.contacloud.app.services.Fiscal607Fixtures.*;
class Fiscal607FormatoTest {
 final Fiscal607Motor motor=new Fiscal607Motor();final Fiscal607Formato format=new Fiscal607Formato();
 @Test void goldenFileMatchesOfficialHeaderFieldOrderEmptyZeroAndLineEndings()throws Exception{var d=invoice("B0100000001","100");byte[] actual=format.generate("101111111",motor.prepare(NOV,policy(),List.of(d)));try(var in=getClass().getResourceAsStream("/fiscal/607/DGII-607-2018-NG05-2019.txt")){assertThat(in).isNotNull();assertThat(actual).isEqualTo(in.readAllBytes());}var lines=new String(actual,StandardCharsets.US_ASCII).split("\\r\\n");assertThat(lines).hasSize(2);assertThat(lines[1].split("\\|",-1)).hasSize(23);assertThat(actual[actual.length-1]).isNotEqualTo((byte)'\n');}
 @Test void onlyIndividualRecordsAppearInTxt(){var ds=motor.prepare(NOV,policy(),List.of(invoice("B0100000001","100"),invoice("B0200000002","90")));var txt=new String(format.generate("101111111",ds),StandardCharsets.US_ASCII);assertThat(txt).startsWith("607|101111111|202611|1\r\n").doesNotContain("B0200000002");}
 @Test void summaryOnlyAndZeroActivityNeverGenerateEmptyTxt(){assertThatThrownBy(()->format.generate("101111111",motor.prepare(NOV,policy(),List.of()))).isInstanceOf(ReglaNegocioException.class);assertThatThrownBy(()->format.generate("101111111",motor.prepare(NOV,policy(),List.of(invoice("B0200000001","100"))))).isInstanceOf(ReglaNegocioException.class);}
 @Test void malformedIdentificationIsRejected(){assertThatThrownBy(()->format.generate("bad",motor.prepare(NOV,policy(),List.of(invoice("B0100000001","100"))))).isInstanceOf(ReglaNegocioException.class);}
}
