package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.QrInterno.EntradaPagoQr;
import bo.aportaya.nucleofinanciero.dominio.DestinoDeConfirmacion;
import bo.aportaya.nucleofinanciero.dominio.LigaduraDeRetiro;
import bo.aportaya.nucleofinanciero.dominio.puertos.SegundoFactor;
import bo.aportaya.nucleofinanciero.dominio.puertos.SegundoFactor.Evidencia;
import bo.aportaya.nucleofinanciero.infraestructura.EvidenciaMfaConsumidaRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.QrRepositorio.Qr;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.ZoneOffset;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;

/**
 * CU-12 · el UNICO lugar que decide si quien paga un QR lo confirmo con su segundo factor (decision del usuario, 2026-12-25:
 * siempre, sin importar el monto ni quien cobra).
 *
 * <p>Los dos caminos del pago ({@link QrInterno} entre personas y {@link PagarANegocioPorQr}) piden un {@link Permiso}, que
 * solo se obtiene aca: olvidarse de exigirlo no compila. Se valida antes de la transaccion y se gasta dentro de ella, junto
 * con el movimiento: un pago que no ocurre no le quema la evidencia a nadie, y uno que ocurre no la deja usable.
 */
@Service
public class AutorizacionDePagoQr {

    private static final String PROPOSITO = "RETIRO";

    private final SegundoFactor segundoFactor;
    private final EvidenciaMfaConsumidaRepositorio consumidas;
    private final Reloj reloj;

    public AutorizacionDePagoQr(SegundoFactor segundoFactor, EvidenciaMfaConsumidaRepositorio consumidas, Reloj reloj) {
        this.segundoFactor = segundoFactor;
        this.consumidas = consumidas;
        this.reloj = reloj;
    }

    Permiso exigir(EntradaPagoQr entrada, UUID destinoDeConfirmacion, Dinero importe, ContextoSesion ctx) {
        String factor = entrada.evidenciaMfa()
                .filter(e -> !e.isBlank())
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(12, 15), "Confirma el pago con tu segundo factor. No se te cobro nada."));
        var ligadura = new LigaduraDeRetiro(
                entrada.cuentaOrigenId(), destinoDeConfirmacion, importe, entrada.claveIdempotencia());
        return new Permiso(
                segundoFactor
                        .evidenciaPara(ctx.usuarioId(), factor, ligadura)
                        .orElseThrow(AutorizacionDePagoQr::invalida),
                ligadura);
    }

    /** En la transaccion del pago, con el QR ya bloqueado. Se vuelve a comparar: el permiso es de ese pago y de ningun otro. */
    void gastar(DSLContext dsl, Permiso permiso, Qr qr, EntradaPagoQr entrada, Dinero importe, ContextoSesion ctx) {
        var ejecuta = new LigaduraDeRetiro(
                entrada.cuentaOrigenId(),
                DestinoDeConfirmacion.de(qr.id(), qr.cuentaId()),
                importe,
                entrada.claveIdempotencia());
        if (!ejecuta.equals(permiso.ligadura)) {
            throw invalida();
        }
        var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        boolean gastada = permiso.evidencia
                .jti()
                .map(jti ->
                        Datos.comoSistema(dsl, () -> consumidas.consumir(dsl, jti, ctx.usuarioId(), PROPOSITO, ahora)))
                .orElse(true);
        if (!gastada) {
            throw invalida();
        }
    }

    private static ErrorDeNegocio invalida() {
        return new ErrorDeNegocio(
                CodigoError.de(12, 16),
                "Esa confirmacion no vale para este pago: vencio, ya se uso o era para otro. No se te cobro nada.");
    }

    /** Prueba de que un pago concreto se confirmo. Sin constructor visible: solo {@link #exigir} lo entrega. */
    static final class Permiso {
        private final Evidencia evidencia;
        private final LigaduraDeRetiro ligadura;

        private Permiso(Evidencia evidencia, LigaduraDeRetiro ligadura) {
            this.evidencia = evidencia;
            this.ligadura = ligadura;
        }
    }
}
