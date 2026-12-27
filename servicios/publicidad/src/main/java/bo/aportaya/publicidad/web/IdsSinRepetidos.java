package bo.aportaya.publicidad.web;

import bo.aportaya.publicidad.web.generado.modelo.EntradaSugerenciasLeidas;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.boot.jackson.JsonMixin;

/**
 * {@code marcarSugerenciasLeidas} (contrato 1.4.0, R2-1 de #630): una lista con ids repetidos es 400 {@code AP-VAL-02},
 * como promete el contrato ({@code uniqueItems: true}, «repetidos o mal formados»).
 *
 * <p>Por que aca y no en el controlador: el generador convierte {@code uniqueItems} en {@code Set<UUID>} y Jackson lo
 * llena con un {@code LinkedHashSet}, que descarta el repetido en silencio antes de que el controlador vea el cuerpo
 * (asi respondia 200). El mix-in cambia solo como se lee ese campo: primero como lista, y si al pasarla a conjunto se
 * pierde algo, la entrada no se acepta. El rechazo sale como {@code HttpMessageNotReadableException}, que el manejador
 * comun ya traduce a 400 {@code AP-VAL-02} — el mismo camino que un id mal formado. El mismo UUID escrito con otra
 * caja es el mismo id y tambien es repetido. Decision de Pablo (2026-12-06, AMB-L2-12): se cumple el contrato tal como
 * esta escrito, sin tocarlo.
 */
@JsonMixin(EntradaSugerenciasLeidas.class)
abstract class IdsSinRepetidos {

    @JsonDeserialize(using = Lector.class)
    abstract void setSugerenciaIds(Set<UUID> sugerenciaIds);

    /** Lee el arreglo como lista de UUID y lo rechaza si trae el mismo id mas de una vez. */
    public static final class Lector extends StdDeserializer<Set<UUID>> {

        public Lector() {
            super(Set.class);
        }

        @Override
        public Set<UUID> deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
            JavaType lista = ctxt.getTypeFactory().constructCollectionType(List.class, UUID.class);
            List<UUID> ids = ctxt.readValue(p, lista);
            Set<UUID> unicos = new LinkedHashSet<>(ids);
            if (unicos.contains(null)) {
                return ctxt.reportInputMismatch(this, "sugerenciaIds trae un id nulo");
            }
            if (unicos.size() != ids.size()) {
                return ctxt.reportInputMismatch(this, "sugerenciaIds trae ids repetidos");
            }
            return unicos;
        }
    }
}
