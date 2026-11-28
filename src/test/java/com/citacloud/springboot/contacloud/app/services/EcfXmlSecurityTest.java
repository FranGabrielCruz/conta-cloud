package com.citacloud.springboot.contacloud.app.services;
import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;import java.io.ByteArrayInputStream;
import javax.xml.XMLConstants;import javax.xml.validation.SchemaFactory;
import static org.assertj.core.api.Assertions.*;
class EcfXmlSecurityTest {
 @Test void rechazaDtdYEntidadesExternas(){String xml="<!DOCTYPE ECF [<!ENTITY secreto SYSTEM 'file:///C:/Windows/win.ini'>]><ECF>&secreto;</ECF>";assertThatThrownBy(()->EcfXmlSecurity.leer(xml.getBytes(StandardCharsets.UTF_8))).isInstanceOf(Exception.class);}
 @Test void compilaDiezEsquemasOficialesSinAccesoExterno()throws Exception{for(var tipo:com.citacloud.springboot.contacloud.app.models.EstadoEcf.Tipo.values()){try(var xsd=getClass().getResourceAsStream("/fiscal/dgii/"+tipo+".xsd")){assertThat(xsd).isNotNull();var f=SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);f.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD,"");f.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA,"");assertThat(f.newSchema(new javax.xml.transform.stream.StreamSource(xsd))).isNotNull();}}}
 @Test void unXmlInvalidoNoPasaValidacion(){try(var xsd=getClass().getResourceAsStream("/fiscal/dgii/E31.xsd")){assertThatThrownBy(()->EcfXmlSecurity.validar("<ECF/>".getBytes(StandardCharsets.UTF_8),xsd)).isInstanceOf(ReglaNegocioException.class).hasMessageContaining("validaciones requeridas");}catch(java.io.IOException e){throw new RuntimeException(e);}}
}
