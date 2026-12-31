package bo.aportaya.garantia.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Plata que entro y no tiene donde imputarse: queda anotada en los movimientos del fondo (append-only) sin tocar su saldo,
 * la ve Tesoreria por la alarma ALR-86 y el cierre la aparta. {@code enElFondo}: la plata esta en la billetera del fondo;
 * si no, en el pozo del grupo.
 */
@Component
public class PartidasAAclarar {

    private final FondoRepositorio fondos = new FondoRepositorio();

    /** De que cobro salio la partida: dice contra que cuenta del mayor se devuelve. */
    public enum Origen {
        APORTE,
        REPOSICION,
        SOBRANTE;

        /** Lo que sobra de una cuota cubierta quedo en el pozo del grupo; lo demas, en la billetera del fondo. */
        public boolean enElFondo() {
            return this != SOBRANTE;
        }
    }

    public void anotar(
            DSLContext dsl,
            UUID grupoId,
            UUID referenciaId,
            Dinero monto,
            Origen origen,
            UUID participanteId,
            OffsetDateTime ahora) {
        var del = fondos.delGrupo(dsl, grupoId)
                .orElseThrow(() -> new IllegalStateException("El grupo " + grupoId + " no tiene fondo."));
        var fondo = fondos.bloquear(dsl, del.id()).orElseThrow();
        fondos.registrarMovimiento(
                        dsl,
                        fondo.id(),
                        "AJUSTE_CONTABLE",
                        monto,
                        fondo.saldoDisponible(),
                        origen.enElFondo() ? "PARTIDA_EN_FONDO" : "PARTIDA_EN_POZO",
                        referenciaId,
                        "Partida a aclarar: plata sin imputar",
                        null,
                        "ACLARAR|" + referenciaId,
                        ahora)
                .ifPresent(movimiento -> dsl.execute(
                        """
                        INSERT INTO garantia.paso_de_partida (movimiento_fondo_id, paso, origen, participante_id, registrado_en)
                        VALUES (?, 'ANOTADA', ?, ?, ?::timestamptz)
                        """,
                        movimiento,
                        origen.name(),
                        participanteId,
                        ahora));
    }

    /**
     * La reversa del cobro deshace la partida con otro movimiento. {@code false}: no habia ninguna. Si la partida ya se
     * habia devuelto no hay nada que anular: queda anotado para Tesoreria (ALR-86) y la reversa del resto sigue.
     */
    public boolean anular(DSLContext dsl, UUID referenciaId, OffsetDateTime ahora) {
        var partida = dsl.fetchOptional(
                        "SELECT fondo_id, monto, referencia_tipo FROM garantia.movimiento_fondo WHERE clave_idempotencia = ?",
                        "ACLARAR|" + referenciaId)
                .orElse(null);
        if (partida == null) {
            return false;
        }
        var fondo = fondos.bloquear(dsl, partida.get("fondo_id", UUID.class)).orElseThrow();
        boolean devuelta = dsl.fetchOptional(
                        "SELECT 1 FROM garantia.movimiento_fondo WHERE fondo_id = ? AND clave_idempotencia = ?",
                        fondo.id(),
                        "RESOLVER|" + referenciaId)
                .isPresent();
        fondos.registrarMovimiento(
                dsl,
                fondo.id(),
                "AJUSTE_CONTABLE",
                Dinero.de(partida.get("monto", BigDecimal.class), fondo.moneda()),
                fondo.saldoDisponible(),
                devuelta
                        ? "PARTIDA_DEVUELTA_REVERSADA"
                        : partida.get("referencia_tipo", String.class).replace("PARTIDA_", "ANULA_"),
                referenciaId,
                devuelta
                        ? "Se reverso el cobro de una partida ya devuelta: la ve Tesoreria"
                        : "Partida anulada por la reversa del cobro",
                null,
                (devuelta ? "REVERSADA_DEVUELTA|" : "ANULA_ACLARAR|") + referenciaId,
                ahora);
        return true;
    }

    /** Lo que hay de mas en la billetera del fondo, que el libro cuenta y el saldo del fondo no. */
    public Dinero enElFondo(DSLContext dsl, FondoRepositorio.Fondo fondo) {
        var suma = dsl.fetchSingle(
                        """
                        SELECT COALESCE(SUM(CASE WHEN referencia_tipo = 'PARTIDA_EN_FONDO' THEN monto ELSE -monto END), 0)
                          FROM garantia.movimiento_fondo
                         WHERE fondo_id = ? AND referencia_tipo IN ('PARTIDA_EN_FONDO', 'ANULA_EN_FONDO', 'RESUELTA_EN_FONDO')
                        """,
                        fondo.id())
                .get(0, BigDecimal.class);
        return Dinero.de(suma, fondo.moneda());
    }
}
