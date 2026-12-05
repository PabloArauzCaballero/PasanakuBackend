package bo.aportaya.publicidad.socios.web;

import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.PerfilDelSocio;
import bo.aportaya.publicidad.web.generado.modelo.EntradaPerfilDelSocio;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Type;
import java.util.Map;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdviceAdapter;

/**
 * CU-146 · los campos PROTEGIDOS del PATCH del perfil se revisan ANTES que cualquier otro desconocido (el contrato lo
 * pide): Jackson corta en el PRIMER campo que no conoce, asi que {@code {"otro":1,"razonSocial":"x"}} daba 400 por
 * {@code otro}. Aca se mira el cuerpo entero como arbol: si nombra un protegido → 422 AP-CU146-01 con ese campo (R0-641
 * BAJA-1). Un cuerpo que no es JSON sigue su camino normal (400 del manejador de cuerpos ilegibles).
 */
@ControllerAdvice
class ProtegidosDelPerfilPrimero extends RequestBodyAdviceAdapter {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Override
    public boolean supports(
            MethodParameter parametro, Type tipo, Class<? extends HttpMessageConverter<?>> convertidor) {
        return tipo == EntradaPerfilDelSocio.class;
    }

    @Override
    public HttpInputMessage beforeBodyRead(
            HttpInputMessage mensaje,
            MethodParameter parametro,
            Type tipo,
            Class<? extends HttpMessageConverter<?>> convertidor)
            throws IOException {
        byte[] cuerpo = mensaje.getBody().readAllBytes();
        JsonNode arbol;
        try {
            arbol = JSON.readTree(cuerpo);
        } catch (JsonProcessingException noEsJson) {
            arbol = null;
        }
        if (arbol != null && arbol.isObject()) {
            for (String campo : PerfilDelSocio.PROTEGIDOS) {
                if (arbol.has(campo)) {
                    throw new ErrorDeSocio(
                            422,
                            "AP-CU146-01",
                            "Ese dato identifica legalmente al socio y solo cambia con un expediente nuevo.",
                            Map.of("campo", campo));
                }
            }
        }
        HttpHeaders cabeceras = mensaje.getHeaders();
        return new HttpInputMessage() {
            @Override
            public InputStream getBody() {
                return new ByteArrayInputStream(cuerpo);
            }

            @Override
            public HttpHeaders getHeaders() {
                return cabeceras;
            }
        };
    }
}
