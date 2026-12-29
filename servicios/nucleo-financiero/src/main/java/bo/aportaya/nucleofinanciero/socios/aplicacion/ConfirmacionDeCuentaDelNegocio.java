package bo.aportaya.nucleofinanciero.socios.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.DestinoDeConfirmacion;
import bo.aportaya.nucleofinanciero.dominio.LigaduraDeRetiro;
import bo.aportaya.nucleofinanciero.dominio.Proposito;
import bo.aportaya.nucleofinanciero.dominio.puertos.SegundoFactor;
import bo.aportaya.nucleofinanciero.dominio.puertos.SegundoFactor.Evidencia;
import bo.aportaya.nucleofinanciero.infraestructura.EvidenciaMfaConsumidaRepositorio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CU149CuentaDelNegocioDeSocio.EntradaCuenta;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * CU-149 · la confirmacion con que un usuario del socio registra o cambia la cuenta del negocio: vale para ESTE negocio, ESTE
 * banco y numero y ESTA clave, con el proposito {@code CAMBIO_CUENTA}. No admite otra: ni la de un retiro ni una sin ligar.
 */
@Component
public class ConfirmacionDeCuentaDelNegocio {

    private static final CodigoError MFA_REQUERIDO = CodigoError.de(11, 2);
    private static final CodigoError MFA_INVALIDO = CodigoError.de(11, 7);

    private final SegundoFactor segundoFactor;
    private final EvidenciaMfaConsumidaRepositorio consumidas;
    private final Reloj reloj;

    public ConfirmacionDeCuentaDelNegocio(
            SegundoFactor segundoFactor, EvidenciaMfaConsumidaRepositorio consumidas, Reloj reloj) {
        this.segundoFactor = segundoFactor;
        this.consumidas = consumidas;
        this.reloj = reloj;
    }

    /** Fuera de la transaccion: puede llamar a otro servicio. Vacio si la evidencia no vale para esta cuenta. */
    Optional<Evidencia> validar(UUID socioId, EntradaCuenta entrada, String clave, ContextoSesion ctx) {
        if (falta(entrada)) {
            return Optional.empty();
        }
        var cambio = new LigaduraDeRetiro(
                Proposito.CAMBIO_CUENTA,
                socioId,
                DestinoDeConfirmacion.deCuentaDelNegocio(entrada.entidadFinanciera(), entrada.numeroCuenta()),
                Dinero.de("0.00", Moneda.BOB),
                clave);
        return segundoFactor.evidenciaPara(ctx.usuarioId(), entrada.evidenciaMfa(), cambio);
    }

    /** Dentro de la transaccion del registro y ya sabiendo que es nuevo: si el registro no ocurre, la evidencia no se pierde. */
    void gastar(DSLContext dsl, EntradaCuenta entrada, Optional<Evidencia> evidencia, ContextoSesion ctx) {
        if (falta(entrada)) {
            throw new ErrorDeNegocio(
                    MFA_REQUERIDO, "Confirma el cambio de la cuenta del negocio con tu segundo factor (evidenciaMfa).");
        }
        boolean vale = evidencia.isPresent()
                && evidencia
                        .get()
                        .jti()
                        .map(jti -> Datos.comoSistema(
                                dsl,
                                () -> consumidas.consumir(
                                        dsl,
                                        jti,
                                        ctx.usuarioId(),
                                        Proposito.CAMBIO_CUENTA.name(),
                                        reloj.ahora().atOffset(ZoneOffset.UTC))))
                        .orElse(true);
        if (!vale) {
            throw new ErrorDeNegocio(
                    MFA_INVALIDO,
                    "La confirmacion de segundo factor no es valida, vencio o ya se uso: pedi una nueva.");
        }
    }

    private static boolean falta(EntradaCuenta entrada) {
        return entrada.evidenciaMfa() == null || entrada.evidenciaMfa().isBlank();
    }
}
