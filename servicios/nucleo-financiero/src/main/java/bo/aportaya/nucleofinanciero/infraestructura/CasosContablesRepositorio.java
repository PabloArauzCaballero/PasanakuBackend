package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.plataforma.datos.Datos;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/** CU-230 · los casos de diferencia contable. Los pasos los escribe la base con cada cambio de estado (R-CTB-26). */
@Component
public class CasosContablesRepositorio {

    /** Los que estan sin cerrar primero, y despues por antiguedad de apertura. */
    public List<Caso> casos(DSLContext dsl, boolean soloSinCerrar, Optional<Desde> desde, int limite) {
        return dsl.fetch(
                        """
                        SELECT * FROM nucleo_financiero.caso_contable
                         WHERE (NOT CAST(? AS boolean) OR estado <> 'CERRADO')
                           AND (CAST(? AS timestamptz) IS NULL
                                OR (abierto_en, id) < (CAST(? AS timestamptz), CAST(? AS uuid)))
                         ORDER BY abierto_en DESC, id DESC LIMIT ?
                        """,
                        soloSinCerrar,
                        desde.map(Desde::abiertoEn).orElse(null),
                        desde.map(Desde::abiertoEn).orElse(null),
                        desde.map(Desde::id).orElse(null),
                        limite)
                .map(CasosContablesRepositorio::caso);
    }

    public Optional<Caso> bloquear(DSLContext dsl, UUID id) {
        return dsl
                .fetch("SELECT * FROM nucleo_financiero.caso_contable WHERE id = CAST(? AS uuid) FOR UPDATE", id)
                .stream()
                .findFirst()
                .map(CasosContablesRepositorio::caso);
    }

    public List<Paso> pasos(DSLContext dsl, List<UUID> casos) {
        return dsl.fetch(
                        """
                        SELECT caso_contable_id, paso, hecho_por, nota, ocurrido_en FROM nucleo_financiero.paso_caso_contable
                         WHERE caso_contable_id = ANY(CAST(? AS uuid[])) ORDER BY ocurrido_en, id
                        """,
                        (Object) casos.toArray(UUID[]::new))
                .map(f -> new Paso(
                        f.get("caso_contable_id", UUID.class),
                        f.get("paso", String.class),
                        Optional.ofNullable(f.get("hecho_por", UUID.class)),
                        Optional.ofNullable(f.get("nota", String.class)),
                        f.get("ocurrido_en", OffsetDateTime.class)));
    }

    public void explicar(DSLContext dsl, UUID id, UUID quien, String explicacion, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE nucleo_financiero.caso_contable
                   SET estado = 'EXPLICADO', explicado_por = CAST(? AS uuid), explicado_en = CAST(? AS timestamptz), explicacion = ?,
                       devuelto_por = NULL, motivo_devolucion = NULL
                 WHERE id = CAST(? AS uuid) AND estado = 'ABIERTO'
                """,
                quien,
                ahora,
                explicacion,
                id);
    }

    public void devolver(DSLContext dsl, UUID id, UUID quien, String motivo) {
        dsl.execute(
                """
                UPDATE nucleo_financiero.caso_contable
                   SET estado = 'ABIERTO', explicado_por = NULL, explicado_en = NULL, explicacion = NULL,
                       devuelto_por = CAST(? AS uuid), motivo_devolucion = ?
                 WHERE id = CAST(? AS uuid) AND estado = 'EXPLICADO'
                """,
                quien,
                motivo,
                id);
    }

    public void cerrar(DSLContext dsl, UUID id, UUID quien, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE nucleo_financiero.caso_contable
                   SET estado = 'CERRADO', cerrado_por = CAST(? AS uuid), cerrado_en = CAST(? AS timestamptz)
                 WHERE id = CAST(? AS uuid) AND estado = 'EXPLICADO'
                """,
                quien,
                ahora,
                id);
    }

    /** Lo mismo que exige la base al cerrar: el ultimo control da igual. Una billetera que coincide no deja fila. */
    public boolean yaDaIgual(DSLContext dsl, Caso caso) {
        List<String> resultado = dsl.fetch(
                        """
                        SELECT r.resultado FROM nucleo_financiero.resultado_control_contable r
                         WHERE r.control_contable_id = (SELECT c.id FROM nucleo_financiero.control_contable c
                                                         ORDER BY c.corrido_en DESC, c.id DESC LIMIT 1)
                           AND r.comparacion = ? AND r.clave = ? AND r.moneda = ?
                        """,
                        caso.comparacion(),
                        caso.clave(),
                        caso.moneda())
                .getValues("resultado", String.class);
        return resultado.isEmpty() ? caso.comparacion().equals("BILLETERA") : resultado.equals(List.of("IGUAL"));
    }

    /** De quien son esas billeteras: para dejar el rastro de la lectura a nombre de cada persona. Con el rol de sistema, porque
     * a quien consulta la base no le muestra billeteras ajenas; solo sale el identificador. */
    public List<UUID> personasDe(DSLContext dsl, List<UUID> billeteras) {
        if (billeteras.isEmpty()) {
            return List.of();
        }
        return Datos.comoSistema(
                dsl,
                () -> dsl.fetch(
                                """
                                SELECT DISTINCT usuario_id FROM nucleo_financiero.cuenta_billetera
                                 WHERE id = ANY(CAST(? AS uuid[])) AND usuario_id IS NOT NULL
                                """,
                                (Object) billeteras.toArray(UUID[]::new))
                        .getValues("usuario_id", UUID.class));
    }

    private static Caso caso(Record f) {
        return new Caso(
                f.get("id", UUID.class),
                f.get("comparacion", String.class),
                f.get("clave", String.class),
                f.get("moneda", String.class),
                f.get("diferencia_al_abrir", BigDecimal.class),
                f.get("estado", String.class),
                f.get("abierto_en", OffsetDateTime.class),
                Optional.ofNullable(f.get("explicado_por", UUID.class)));
    }

    public record Caso(
            UUID id,
            String comparacion,
            String clave,
            String moneda,
            BigDecimal diferenciaAlAbrir,
            String estado,
            OffsetDateTime abiertoEn,
            Optional<UUID> explicadoPor) {}

    public record Paso(
            UUID casoId, String paso, Optional<UUID> hechoPor, Optional<String> nota, OffsetDateTime ocurridoEn) {}

    /** Desde donde seguir la lista. */
    public record Desde(OffsetDateTime abiertoEn, UUID id) {}
}
