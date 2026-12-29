package bo.aportaya.cumplimiento.cribados.infraestructura;

import bo.aportaya.cumplimiento.cribados.dominio.DocumentosEnKyc;
import bo.aportaya.cumplimiento.cribados.dominio.FuentesDelCribado.NoDisponible;
import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.HttpServerErrorException;

/**
 * Como el cribado de personas le pregunta a {@code identidad} y a {@code kyc}: con la identidad {@code SERVICIO_CUMPLIMIENTO}, tiempo
 * maximo y circuito. Sin credencial, sin respuesta, con un 4xx o 5xx, o con un cuerpo fuera de contrato es
 * {@link NoDisponible}: el cribado queda pendiente, nunca limpio. El motivo no lleva datos de personas.
 */
final class PreguntaDelCribado {

    /** El tope por pedido de los dos contratos. */
    static final int POR_PEDIDO = 200;

    /** kyc: a este ambiente le falta la clave de las huellas. */
    private static final String SIN_CLAVE = "AP-CU143-17";

    private final ClienteConCircuito cliente;
    private final CredencialDeServicio credencial;
    private final String aQuien;

    PreguntaDelCribado(ClienteConCircuito cliente, CredencialDeServicio credencial, String aQuien) {
        this.cliente = cliente;
        this.credencial = credencial;
        this.aQuien = aQuien;
    }

    /** {@code lista} es el campo de la respuesta que tiene las filas. */
    <T> List<T> pedir(String ruta, Object cuerpo, String lista, Function<JsonNode, T> leer) {
        String token =
                credencial.vigente().orElseThrow(() -> new NoDisponible(aQuien + ": sin credencial de servicio"));
        JsonNode respuesta;
        try {
            respuesta = cliente.ejecutar(rest -> rest.post()
                    .uri(ruta)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(cuerpo)
                    .retrieve()
                    .body(JsonNode.class));
        } catch (HttpServerErrorException.ServiceUnavailable noPuede) {
            if (noPuede.getResponseBodyAsString().contains(SIN_CLAVE)) {
                throw new DocumentosEnKyc.SinClave();
            }
            throw new NoDisponible(aQuien + ": " + noPuede.getClass().getSimpleName());
        } catch (RuntimeException noSePudo) {
            throw new NoDisponible(aQuien + ": " + noSePudo.getClass().getSimpleName());
        }
        if (respuesta == null || !respuesta.path(lista).isArray()) {
            throw fueraDeContrato();
        }
        try {
            List<T> filas = new ArrayList<>();
            respuesta.path(lista).forEach(n -> filas.add(leer.apply(n)));
            return filas;
        } catch (IllegalArgumentException | java.time.format.DateTimeParseException ilegible) {
            throw fueraDeContrato();
        }
    }

    NoDisponible fueraDeContrato() {
        return new NoDisponible(aQuien + ": la respuesta no cumple el contrato");
    }

    static <T> List<List<T>> enTandas(List<T> todos) {
        List<List<T>> tandas = new ArrayList<>();
        for (int i = 0; i < todos.size(); i += POR_PEDIDO) {
            tandas.add(todos.subList(i, Math.min(i + POR_PEDIDO, todos.size())));
        }
        return tandas;
    }
}
