package bo.aportaya.publicidad.socios.infraestructura;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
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

    /**
     * Hasta cuando vale la declaracion de no tener relacion (R-PUB-54): la ultima que no vencio y es posterior al ultimo cambio
     * de representante legal.
     */
    public Optional<OffsetDateTime> declaracionVigente(
            DSLContext dsl, UUID socioId, UUID declarante, OffsetDateTime ahora) {
        return dsl
                .fetch(
                        """
                        SELECT d.vence_en FROM publicidad.declaracion_sin_vinculo d
                         WHERE d.socio_comercial_id = ?::uuid AND d.declarante_id = ?::uuid AND d.vence_en > ?::timestamptz
                           AND NOT EXISTS (SELECT 1 FROM publicidad.representante_legal_anterior r
                                            WHERE r.socio_comercial_id = d.socio_comercial_id
                                              AND r.reemplazado_en >= d.declarada_en)
                         ORDER BY d.vence_en DESC LIMIT 1
                        """,
                        socioId,
                        declarante,
                        ahora)
                .stream()
                .findFirst()
                .map(f -> f.get("vence_en", OffsetDateTime.class));
    }

    /** Vale un año desde hoy; solo se agrega. */
    public OffsetDateTime declarar(DSLContext dsl, UUID socioId, UUID declarante, OffsetDateTime ahora) {
        OffsetDateTime vence = ahora.plusYears(1);
        dsl.execute(
                """
                INSERT INTO publicidad.declaracion_sin_vinculo (socio_comercial_id, declarante_id, declarada_en, vence_en)
                VALUES (?::uuid, ?::uuid, ?::timestamptz, ?::timestamptz)
                """,
                socioId,
                declarante,
                ahora,
                vence);
        return vence;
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
