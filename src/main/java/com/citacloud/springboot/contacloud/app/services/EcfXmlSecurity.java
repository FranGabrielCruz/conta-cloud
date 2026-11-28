package com.citacloud.springboot.contacloud.app.services;
import com.citacloud.springboot.contacloud.app.errors.ErrorCode;
import java.io.*;import java.nio.file.*;import java.security.*;import java.security.cert.X509Certificate;import java.util.*;
import javax.xml.XMLConstants;import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.*;import javax.xml.transform.dom.DOMSource;import javax.xml.transform.stream.StreamResult;
import javax.xml.validation.SchemaFactory;
import javax.xml.crypto.dsig.*;import javax.xml.crypto.dsig.dom.DOMSignContext;
import javax.xml.crypto.dsig.keyinfo.*;
/** Utilidades de validación y firma; certificados y secretos se resuelven exclusivamente en backend. */
public final class EcfXmlSecurity {
 private EcfXmlSecurity(){}
 public static org.w3c.dom.Document leer(byte[] xml)throws Exception{
  if(xml==null||xml.length==0||xml.length>10485760)throw new IllegalArgumentException("XML fuera de tamaño permitido");
  var f=DocumentBuilderFactory.newInstance();f.setNamespaceAware(true);f.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);f.setFeature("http://xml.org/sax/features/external-general-entities",false);f.setFeature("http://xml.org/sax/features/external-parameter-entities",false);f.setXIncludeAware(false);f.setExpandEntityReferences(false);f.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD,"");f.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA,"");return f.newDocumentBuilder().parse(new ByteArrayInputStream(xml));
 }
 public static void validar(byte[] xml,InputStream xsd){try{
  var schema=SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);schema.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD,"");schema.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA,"");var validador=schema.newSchema(new javax.xml.transform.stream.StreamSource(xsd)).newValidator();validador.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD,"");validador.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA,"");validador.validate(new DOMSource(leer(xml)));
 }catch(Exception ex){throw new ReglaNegocioException(ErrorCode.ECF_XML_VALIDATION_FAILED,"El comprobante electrónico no cumple las validaciones requeridas para su envío.",ex);}}
 public static byte[] firmar(byte[] xml,Path certificado,char[] password,String alias){try{
  KeyStore store=KeyStore.getInstance("PKCS12");try(var in=Files.newInputStream(certificado)){store.load(in,password);}String nombre=alias;
  if(nombre==null){var aliases=Collections.list(store.aliases()).stream().filter(a->{try{return store.isKeyEntry(a);}catch(KeyStoreException ex){return false;}}).toList();if(aliases.size()!=1)throw new KeyStoreException("Seleccione el alias del certificado de firma");nombre=aliases.getFirst();}
  var cert=(X509Certificate)store.getCertificate(nombre);try{cert.checkValidity();}catch(java.security.cert.CertificateException ex){throw new ReglaNegocioException(ErrorCode.ECF_CERTIFICATE_EXPIRED,"No se puede firmar el comprobante electrónico porque el certificado digital de la empresa no está vigente.");}
  PrivateKey key=(PrivateKey)store.getKey(nombre,password);var doc=leer(xml);var factory=XMLSignatureFactory.getInstance("DOM");var reference=factory.newReference("",factory.newDigestMethod(DigestMethod.SHA256,null),List.of(factory.newTransform(Transform.ENVELOPED,(javax.xml.crypto.dsig.spec.TransformParameterSpec)null)),null,null);
  var info=factory.newSignedInfo(factory.newCanonicalizationMethod(CanonicalizationMethod.INCLUSIVE,(javax.xml.crypto.dsig.spec.C14NMethodParameterSpec)null),factory.newSignatureMethod(SignatureMethod.RSA_SHA256,null),List.of(reference));var kif=factory.getKeyInfoFactory();KeyInfo ki=kif.newKeyInfo(List.of(kif.newX509Data(List.of(cert))));factory.newXMLSignature(info,ki).sign(new DOMSignContext(key,doc.getDocumentElement()));
  var tf=TransformerFactory.newInstance();tf.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD,"");tf.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET,"");var transformer=tf.newTransformer();transformer.setOutputProperty(OutputKeys.ENCODING,"UTF-8");var out=new ByteArrayOutputStream();transformer.transform(new DOMSource(doc),new StreamResult(out));return out.toByteArray();
 }catch(ReglaNegocioException ex){throw ex;}catch(Exception ex){throw new ReglaNegocioException(ErrorCode.ECF_SIGNATURE_FAILED,"No fue posible firmar digitalmente el comprobante.");}}
}
