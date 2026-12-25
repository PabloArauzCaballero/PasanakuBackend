package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio.Cuenta;
import bo.aportaya.nucleofinanciero.infraestructura.LimiteRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRecargaRepositorio;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * El saldo maximo que una billetera puede tener (condicion 92): lo que entraria de mas por una carga o por una transferencia se
 * RECHAZA antes de cobrar o de mover nada (decision C de Pablo, 2026-12-10), sin acreditar «hasta el tope».
 *
 * <p>Rige el menor de dos: el del nivel de la persona ({@code SALDO_MAXIMO} en el catalogo de limites, que valida Cumplimiento) y el
 * tope del servicio por moneda, que es configuracion OBLIGATORIA y sin valor por defecto. Un nivel sin valor en esa moneda no es
 * «sin techo»: se rechaza (CU-40, denegar por omision).
 *
 * <p>Solo frena lo que la persona o alguien elige mandarle. Su turno, un rescate, una devolucion o un reverso son plata suya y no
 * pasan por aca. Tampoco se le saca nada a quien ya esta por encima, por ejemplo porque bajo su nivel.
 *
 * <p>Quien llama ya tiene la billetera tomada: dos entradas a la vez se turnan y la segunda ve la primera.
 */
@Component
public class SaldoMaximoDeBilletera {

    static final String CONCEPTO = "SALDO_MAXIMO";

    private final Dinero bob;
    private final Dinero usd;
    private final LimiteRepositorio limites;
    private final OrdenRecargaRepositorio ordenes;
    private final Reloj reloj;

    public SaldoMaximoDeBilletera(
            @Value("${aportaya.recarga.saldo-maximo.bob}") String bob,
            @Value("${aportaya.recarga.saldo-maximo.usd}") String usd,
            LimiteRepositorio limites,
            OrdenRecargaRepositorio ordenes,
            Reloj reloj) {
        this.bob = positivo("aportaya.recarga.saldo-maximo.bob", bob, Moneda.BOB);
        this.usd = positivo("aportaya.recarga.saldo-maximo.usd", usd, Moneda.USD);
        this.limites = limites;
        this.ordenes = ordenes;
        this.reloj = reloj;
    }

    /** El tope del servicio en esa moneda, sea cual sea el nivel. */
    protected final Dinero delServicio(Moneda moneda) {
        return switch (moneda) {
            case BOB -> bob;
            case USD -> usd;
        };
    }

    /** El de su nivel. El nivel sale de la fila tomada: puede haber cambiado recien. */
    protected Optional<Dinero> delNivel(DSLContext dsl, Cuenta cuenta) {
        LocalDate hoy = reloj.ahora().atOffset(ZoneOffset.UTC).toLocalDate();
        return limites.vigentes(dsl, CONCEPTO, cuenta.nivelDiligencia(), hoy).stream()
                .flatMap(l -> l.montoMaximo().stream())
                .filter(maximo -> maximo.moneda() == cuenta.moneda())
                .reduce((uno, otro) -> uno.esMayorQue(otro) ? otro : uno);
    }

    /** AP-CU10-02 · la propia carga. Dice cuanto se puede cargar todavia: es su saldo. */
    public void exigirQueQuepaLaCarga(DSLContext dsl, Cuenta cuenta, Dinero acreditara) {
        Dinero maximo = maximo(dsl, cuenta);
        Dinero margen = maximo.menos(comprometido(dsl, cuenta));
        if (!acreditara.esMayorQue(margen)) {
            return;
        }
        boolean lleno = margen.esCero() || margen.esNegativo();
        throw new ErrorDeNegocio(
                CodigoError.de(10, 2),
                lleno
                        ? "Tu billetera ya llego al maximo de tu nivel (" + maximo
                                + "). No se te cobro nada. Usa saldo o subi de nivel para volver a cargar."
                        : "Con esta carga pasarias el maximo de tu nivel (" + maximo + "). Hoy podes cargar hasta "
                                + margen + ". No se te cobro nada.",
                Map.of(
                        "disponible", (lleno ? Dinero.cero(cuenta.moneda()) : margen).toString(),
                        "moneda", cuenta.moneda().name()));
    }

    /** Si le entra ese importe sin pasar el maximo. Sin maximo configurado para su nivel, no. */
    boolean leEntra(DSLContext dsl, Cuenta cuenta, Dinero monto) {
        Dinero quedaria = comprometido(dsl, cuenta).mas(monto);
        return elMenor(dsl, cuenta)
                .filter(maximo -> !quedaria.esMayorQue(maximo))
                .isPresent();
    }

    /**
     * Una carga ya pagada se acredita siempre, aunque mientras tanto haya entrado otra plata y ahora pase el maximo: es de la
     * persona. Cumplimiento recibe el aviso, sin importes, y no puede cargar mas hasta que baje.
     */
    void avisarSiQuedoEncima(DSLContext dsl, Outbox outbox, Cuenta cuenta, UUID transaccionId, ContextoSesion ctx) {
        Dinero tiene = cuenta.disponible().mas(cuenta.retenido());
        if (elMenor(dsl, cuenta).filter(maximo -> !tiene.esMayorQue(maximo)).isPresent()) {
            return;
        }
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "nucleo_financiero.saldo_maximo_superado",
                        "cuenta_billetera",
                        cuenta.id(),
                        Map.of(
                                "cuentaBilleteraId", cuenta.id().toString(),
                                "usuarioId", cuenta.usuarioId().toString(),
                                "transaccionId", transaccionId.toString()),
                        UUID.fromString(ctx.traza().id())));
    }

    private Dinero maximo(DSLContext dsl, Cuenta cuenta) {
        return elMenor(dsl, cuenta)
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(40, 1), "No hay un saldo maximo configurado para esa billetera: no se acepta."));
    }

    private Optional<Dinero> elMenor(DSLContext dsl, Cuenta cuenta) {
        Dinero delServicio = delServicio(cuenta.moneda());
        return delNivel(dsl, cuenta).map(suyo -> suyo.esMayorQue(delServicio) ? delServicio : suyo);
    }

    /**
     * Todo lo que tiene (disponible y retenido) mas lo que ya prometen sus cargas pendientes y vigentes; sin sumarlas, dos cargas
     * pedidas a la vez pasarian las dos.
     */
    private Dinero comprometido(DSLContext dsl, Cuenta cuenta) {
        var prometido =
                ordenes.pendienteDeAcreditar(dsl, cuenta.id(), reloj.ahora().atOffset(ZoneOffset.UTC));
        return cuenta.disponible().mas(cuenta.retenido()).mas(Dinero.de(prometido, cuenta.moneda()));
    }

    private static Dinero positivo(String propiedad, String valor, Moneda moneda) {
        if (valor == null || valor.isBlank()) {
            throw new IllegalStateException(
                    propiedad + " es obligatoria: el saldo maximo lo define Pablo, no el codigo");
        }
        Dinero dinero;
        try {
            dinero = Dinero.de(new BigDecimal(valor.trim()), moneda);
        } catch (NumberFormatException | ArithmeticException e) {
            throw new IllegalStateException(propiedad + " no es un importe decimal valido", e);
        }
        if (dinero.esCero() || dinero.esNegativo()) {
            throw new IllegalStateException(propiedad + " tiene que ser mayor que cero");
        }
        return dinero;
    }
}
