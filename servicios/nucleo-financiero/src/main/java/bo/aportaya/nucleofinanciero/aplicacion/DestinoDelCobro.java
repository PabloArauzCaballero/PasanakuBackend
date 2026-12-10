package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.CuentasDeSistemaRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.DestinoRepositorio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * Adónde va un aporte cobrado. El recargo por mora no es del grupo: va al fondo de garantía (tableros, D1). Repartirlo
 * en el pozo sería premiar a todos con la mora de uno. Un evento sin {@code tipo} (anterior al campo) va al grupo,
 * como siempre: así conviven el productor viejo y el nuevo durante el despliegue.
 */
enum DestinoDelCobro {
    GRUPO("SALDO_GRUPOS", "El grupo", "La billetera del grupo", "APORTE_A_GRUPO", "Aporte cobrado, pago "),
    FONDO_GARANTIA(
            // La misma cuenta lógica que usa garantia para sus coberturas.
            "FONDO_DE_GARANTIA",
            "El fondo de garantia",
            "La billetera del fondo de garantia",
            "RECARGO_MORA",
            "Recargo por mora cobrado, pago "),
    /** H3.S1.M6: un pago tardio que salda la deuda con el fondo (lo cubrio el fondo por esa persona). Solo por QR. */
    RECUPERACION_FONDO(
            "RESERVA_RESPALDO",
            "El fondo de garantia",
            "La billetera del fondo de garantia",
            "REPOSICION_GARANTIA",
            "Recuperacion de la deuda con el fondo, pago "),
    /** H3.S1.M6: lo que sobra de un pago tardio vuelve a la billetera de la persona (D22). Solo por QR. */
    A_FAVOR_DEL_PARTICIPANTE(
            "SALDO_USUARIOS",
            "El participante",
            "La billetera del participante",
            "RECARGA",
            "Pago tardio acreditado a la billetera, pago ");

    /** El tipo de obligación que NO es del grupo. */
    static final String RECARGO_MORA = "RECARGO_MORA";

    final String cuentaLogica;
    final String quien;
    final String billetera;
    final String tipoTransaccion;
    final String glosa;

    DestinoDelCobro(String cuentaLogica, String quien, String billetera, String tipoTransaccion, String glosa) {
        this.cuentaLogica = cuentaLogica;
        this.quien = quien;
        this.billetera = billetera;
        this.tipoTransaccion = tipoTransaccion;
        this.glosa = glosa;
    }

    static DestinoDelCobro de(Optional<String> tipoDeObligacion) {
        return tipoDeObligacion
                .map(tipo -> switch (tipo) {
                    case RECARGO_MORA -> FONDO_GARANTIA;
                    case "RECUPERACION_FONDO" -> RECUPERACION_FONDO;
                    case "A_FAVOR_DEL_PARTICIPANTE" -> A_FAVOR_DEL_PARTICIPANTE;
                    default -> GRUPO;
                })
                .orElse(GRUPO);
    }

    /** Los destinos de un pago tardio no salen de una billetera: solo existen para un cobro que entra por el banco (QR). */
    boolean soloPorQr() {
        return this == RECUPERACION_FONDO || this == A_FAVOR_DEL_PARTICIPANTE;
    }

    /** La billetera que recibe, en esa moneda: la del grupo, o la de sistema del fondo (una por moneda). */
    Optional<UUID> cuenta(
            DSLContext dsl,
            DestinoRepositorio destinos,
            CuentasDeSistemaRepositorio sistema,
            UUID grupoId,
            UUID usuarioId,
            Moneda m) {
        return switch (this) {
            case FONDO_GARANTIA, RECUPERACION_FONDO -> sistema.fondoDeGarantia(dsl, m);
            case A_FAVOR_DEL_PARTICIPANTE -> destinos.cuentaDeUsuarioEn(dsl, usuarioId, m.name());
            default -> destinos.cuentaDeGrupoEn(dsl, grupoId, m.name());
        };
    }
}
