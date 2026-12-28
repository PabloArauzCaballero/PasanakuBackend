package bo.aportaya.auditoria.infraestructura;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/** CU-58 · lo que hace falta para volver a armar el archivo de una exportacion. */
@Repository
public class ArchivoDeReporteRepositorio {

    public record Origen(
            UUID definicionId,
            String tipo,
            String nombre,
            String formato,
            String huella,
            List<String> columnas,
            Map<String, String> parametros) {}

    public Optional<Origen> origen(DSLContext dsl, UUID exportacionId) {
        var fila = dsl.fetchOne(
                """
                SELECT d.id AS definicion_id, d.tipo, d.nombre, x.formato, e.hash_resultado, e.id AS ejecucion_id
                  FROM auditoria.exportacion_reporte x
                  JOIN auditoria.ejecucion_reporte e ON e.id = x.ejecucion_id
                  JOIN auditoria.definicion_reporte d ON d.id = e.definicion_id
                 WHERE x.id = ?
                """,
                exportacionId);
        if (fila == null) {
            return Optional.empty();
        }
        var parametros = new LinkedHashMap<String, String>();
        dsl.fetch(
                        """
                        SELECT p.key AS clave, p.value AS valor
                          FROM auditoria.ejecucion_reporte e, LATERAL jsonb_each_text(e.parametros) p
                         WHERE e.id = ?
                        """,
                        fila.get("ejecucion_id", UUID.class))
                .forEach(p -> parametros.put(p.get("clave", String.class), p.get("valor", String.class)));
        var columnas = dsl.fetch(
                        """
                        SELECT c.nombre
                          FROM auditoria.definicion_reporte d,
                               LATERAL jsonb_array_elements_text(d.columnas) WITH ORDINALITY AS c(nombre, orden)
                         WHERE d.id = ?
                         ORDER BY c.orden
                        """,
                        fila.get("definicion_id", UUID.class))
                .map(c -> c.get("nombre", String.class));
        return Optional.of(new Origen(
                fila.get("definicion_id", UUID.class),
                fila.get("tipo", String.class),
                fila.get("nombre", String.class),
                fila.get("formato", String.class),
                fila.get("hash_resultado", String.class),
                columnas,
                parametros));
    }
}
