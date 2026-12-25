package bo.aportaya.entregas.infraestructura;

import bo.aportaya.entregas.dominio.puertos.ProveedorDeDesembolso;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * DOBLE declarado del proveedor de desembolso (regla 65, D30: beta con pagos simulados). NO es el proveedor real: el
 * adaptador real no existe hasta que se contrate, y cualquier resultado obtenido contra este doble no cuenta como
 * integracion verificada.
 *
 * <p>Formato del cuerpo (propio del doble): {@code {"eventoId","ordenId","exitoso","referencia","codigoError",
 * "mensaje","monto","moneda","tipo"}}; sin {@code tipo} es un pago. Cualquier campo obligatorio ausente o mal formado es {@link AvisoIlegible}; nunca se
 * adivina un valor. El secreto sale de la configuracion y es obligatorio: sin el, el servicio no arranca.
 */
@Component
@ConditionalOnProperty(name = "aportaya.proveedor-desembolso.habilitado", havingValue = "true")
public class ProveedorDeDesembolsoSimulado implements ProveedorDeDesembolso {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final String secreto;

    public ProveedorDeDesembolsoSimulado(@Value("${aportaya.proveedor-desembolso.secreto}") String secreto) {
        if (secreto == null || secreto.isBlank()) {
            throw new IllegalStateException(
                    "aportaya.proveedor-desembolso.secreto es obligatorio con el proveedor de desembolso habilitado");
        }
        this.secreto = secreto;
    }

    @Override
    public Optional<String> secretoDeFirma() {
        return Optional.of(secreto);
    }

    @Override
    public AvisoDelProveedor interpretar(String cuerpoCrudo) throws AvisoIlegible {
        JsonNode raiz;
        try {
            raiz = JSON.readTree(cuerpoCrudo);
        } catch (Exception e) {
            throw new AvisoIlegible("el cuerpo no es JSON");
        }
        if (raiz == null || !raiz.isObject()) {
            throw new AvisoIlegible("el cuerpo no es un objeto");
        }
        String eventoId = texto(raiz, "eventoId");
        UUID ordenId;
        try {
            ordenId = UUID.fromString(texto(raiz, "ordenId"));
        } catch (IllegalArgumentException e) {
            throw new AvisoIlegible("ordenId no es un UUID");
        }
        if (!raiz.path("exitoso").isBoolean()) {
            throw new AvisoIlegible("exitoso debe ser booleano");
        }
        boolean exitoso = raiz.get("exitoso").asBoolean();
        Tipo tipo = tipoDe(raiz);
        if (tipo == Tipo.DEVOLUCION && exitoso) {
            throw new AvisoIlegible("una devolucion no es un pago exitoso");
        }
        if (tipo == Tipo.DEVOLUCION) {
            texto(raiz, "codigoError");
        }
        Dinero monto = null;
        if (exitoso || tipo == Tipo.DEVOLUCION) {
            try {
                monto = Dinero.de(new BigDecimal(texto(raiz, "monto")), Moneda.valueOf(texto(raiz, "moneda")));
            } catch (IllegalArgumentException e) {
                throw new AvisoIlegible("monto o moneda invalidos");
            }
            if (!raiz.hasNonNull("referencia")) {
                throw new AvisoIlegible("falta la referencia del proveedor");
            }
        }
        return new AvisoDelProveedor(
                eventoId,
                ordenId,
                exitoso,
                raiz.path("referencia").asText(null),
                raiz.path("codigoError").asText(null),
                raiz.path("mensaje").asText(null),
                monto,
                tipo);
    }

    private static Tipo tipoDe(JsonNode raiz) throws AvisoIlegible {
        if (!raiz.hasNonNull("tipo")) {
            return Tipo.PAGO;
        }
        try {
            return Tipo.valueOf(texto(raiz, "tipo"));
        } catch (IllegalArgumentException e) {
            throw new AvisoIlegible("tipo desconocido");
        }
    }

    private static String texto(JsonNode raiz, String campo) throws AvisoIlegible {
        JsonNode n = raiz.get(campo);
        if (n == null || !n.isTextual() || n.asText().isBlank()) {
            throw new AvisoIlegible("falta " + campo);
        }
        return n.asText();
    }
}
