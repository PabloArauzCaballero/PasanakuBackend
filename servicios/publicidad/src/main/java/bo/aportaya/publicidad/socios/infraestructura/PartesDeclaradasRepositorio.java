package bo.aportaya.publicidad.socios.infraestructura;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/** Los duenos declarados y los representantes anteriores de un negocio, y el rastro de quien pregunto por ellos (condicion 190). */
@Repository
public class PartesDeclaradasRepositorio {

    public record Dueno(String nombre, String documento) {
        @Override
        public String toString() {
            return "Dueno[REDACTADO]";
        }
    }

    /** Tambien los sustituidos: dejar de figurar no alcanza para dejar de ser parte. */
    public List<Dueno> duenos(DSLContext dsl, UUID socioId) {
        return dsl.fetch(
                        """
                        SELECT DISTINCT nombre, documento FROM publicidad.beneficiario_final_socio
                         WHERE socio_comercial_id = ?::uuid ORDER BY documento, nombre
                        """,
                        socioId)
                .map(f -> new Dueno(f.get("nombre", String.class), f.get("documento", String.class)));
    }

    public boolean fueRepresentante(DSLContext dsl, UUID socioId, UUID usuarioId) {
        return dsl.fetchOne(
                        """
                        SELECT EXISTS (SELECT 1 FROM publicidad.representante_legal_anterior
                                        WHERE socio_comercial_id = ?::uuid AND representante_id = ?::uuid)
                        """,
                        socioId,
                        usuarioId)
                .get(0, Boolean.class);
    }

    /** Quien pregunto, por quien, por que negocio y que se contesto; nunca un nombre, un documento ni por que coincidio. */
    public void registrarConsulta(
            DSLContext dsl,
            UUID consultor,
            UUID consultado,
            UUID socioId,
            boolean vinculado,
            String ip,
            OffsetDateTime ahora) {
        dsl.insertInto(DSL.table(DSL.name("comun", "registro_acceso_datos")))
                .set(DSL.field(DSL.name("usuario_consultor_id"), UUID.class), consultor)
                .set(DSL.field(DSL.name("usuario_afectado_id"), UUID.class), consultado)
                .set(DSL.field(DSL.name("tipo_dato"), String.class), "DOCUMENTO_IDENTIDAD")
                .set(DSL.field(DSL.name("operacion"), String.class), "LECTURA")
                .set(
                        DSL.field(DSL.name("justificacion"), String.class),
                        "CU-145 vinculo con el negocio " + socioId + ": " + (vinculado ? "VINCULADO" : "NO_VINCULADO"))
                .set(DSL.field(DSL.name("cantidad_registros"), Integer.class), 1)
                .set(
                        DSL.field(DSL.name("ip_origen"), String.class),
                        DSL.field("cast({0} as inet)", String.class, DSL.val(ip)))
                .set(DSL.field(DSL.name("fecha_hora"), OffsetDateTime.class), ahora)
                .execute();
    }
}
