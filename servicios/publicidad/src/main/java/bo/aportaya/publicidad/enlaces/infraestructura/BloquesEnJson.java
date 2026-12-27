package bo.aportaya.publicidad.enlaces.infraestructura;

import bo.aportaya.publicidad.enlaces.dominio.Bloque;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.jooq.JSONB;

/** Los bloques tal como viven en la base: un arreglo de {@code {tipo, texto, destino}}. */
final class BloquesEnJson {

    private static final ObjectMapper JSON = new ObjectMapper();

    private BloquesEnJson() {}

    static JSONB escribir(List<Bloque> bloques) {
        try {
            var tipo = JSON.getTypeFactory().constructCollectionType(List.class, Fila.class);
            List<Fila> filas = bloques.stream()
                    .map(b -> new Fila(b.tipo(), b.texto(), b.destino()))
                    .toList();
            return JSONB.valueOf(JSON.writerFor(tipo).writeValueAsString(filas));
        } catch (JsonProcessingException imposible) {
            throw new IllegalStateException("no se pudo escribir la pagina", imposible);
        }
    }

    static List<Bloque> leer(JSONB json) {
        try {
            return JSON.readValue(json.data(), new TypeReference<List<Fila>>() {}).stream()
                    .map(f -> new Bloque(f.tipo(), f.texto(), f.destino()))
                    .toList();
        } catch (JsonProcessingException roto) {
            throw new IllegalStateException("la pagina guardada no se puede leer", roto);
        }
    }

    /** Aparte del record de dominio: {@code esEnlace()} no es un campo. */
    private record Fila(String tipo, String texto, String destino) {}
}
