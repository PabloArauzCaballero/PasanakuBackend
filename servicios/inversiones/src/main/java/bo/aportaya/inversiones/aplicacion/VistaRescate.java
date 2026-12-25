package bo.aportaya.inversiones.aplicacion;

import bo.aportaya.inversiones.infraestructura.InstruccionRepositorio.Instruccion;
import bo.aportaya.inversiones.infraestructura.RescateRepositorio.Rescate;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * Lo que la persona ve de su rescate. «Pendiente» significa pendiente: el dinero NO esta
 * disponible hasta que el aliado confirme los fondos y el libro los acredite.
 */
public record VistaRescate(
        UUID rescateId,
        UUID posicionId,
        String tipo,
        String estado,
        BigDecimal cuotas,
        LocalDate fechaValor,
        OffsetDateTime liquidaEn,
        BigDecimal netoAcreditar,
        String motivoRechazo,
        String mensaje) {

    /**
     * @param capitalAcreditado lo que ya volvio al saldo, si volvio
     * @param rendimientoPendiente la ganancia que el aliado todavia no entrego, si la hay
     */
    static VistaRescate de(
            Rescate r,
            BigDecimal neto,
            Optional<Instruccion> capitalAcreditado,
            Optional<Instruccion> rendimientoPendiente) {
        return new VistaRescate(
                r.id(),
                r.posicionId(),
                r.tipo(),
                r.estado(),
                r.cuotas(),
                r.fechaValor(),
                r.liquidaEn(),
                neto,
                r.motivoRechazo(),
                mensaje(r, capitalAcreditado, rendimientoPendiente));
    }

    private static String importe(Instruccion i) {
        return ("BOB".equals(i.moneda()) ? "Bs" : i.moneda()) + " " + i.monto().toPlainString();
    }

    private static String mensaje(Rescate r, Optional<Instruccion> capital, Optional<Instruccion> rendimiento) {
        String corte = r.fechaValor() == null ? "" : " Corte aplicable: " + r.fechaValor() + ".";
        return switch (r.estado()) {
            case "SOLICITADO" -> "Pedido de rescate registrado; falta enviarlo al aliado." + corte;
            case "PENDIENTE" ->
                "Rescate pendiente: el dinero NO esta disponible hasta que el aliado confirme los fondos." + corte;
            case "INCIERTO" ->
                "No pudimos confirmar el rescate con el aliado; lo vamos a consultar. Tus cuotas siguen comprometidas.";
            case "POR_ACREDITAR" ->
                capital.isPresent() && rendimiento.isPresent()
                        ? "Ya tenes en tu saldo " + importe(capital.get()) + " de tu capital. Faltan "
                                + importe(rendimiento.get())
                                + " de rendimiento: te los acreditamos cuando el aliado nos los entregue."
                        : "El aliado confirmo el rescate; falta acreditarlo en tu saldo.";
            case "LIQUIDADO" -> "Rescate liquidado y acreditado en tu saldo.";
            default -> "El rescate no se concreto; tus cuotas o tu deposito siguen en tu posicion.";
        };
    }
}
