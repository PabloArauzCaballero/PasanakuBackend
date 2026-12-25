package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.ConTurno;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.FactorTotpRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-04 · L2: the session holder rotates their confirmed TOTP from «Mi perfil → Autenticador».
 *
 * <p>Inline step-up: the holder proves possession of the CURRENT factor with a valid code, checked by {@link IntentosDeRotacionTotp#exigir}. That check runs in its own transaction and spends the 30 s step even if the rotation fails
 * afterwards, so the same code cannot be replayed and a wrong guess is not free to retry on the same step.
 *
 * <p>ADR-038 §5: while the cooldown of an assisted factor re-enrolment is running ({@code factorReinscritoDesde}, the
 * same window that {@link CU04StepUp} enforces), the rotation is refused with AP-CU04-11.
 *
 * <p>On success a new PENDING factor is created exactly like a first enrolment and the seed is returned once. The
 * current TOTP keeps working until the new one is confirmed through {@link EnrolarTotp#confirmar}, which then
 * deactivates the previous one: an abandoned rotation never locks the holder out.
 */
@Service
public class RotarTotp {

    static final CodigoError SIN_FACTOR = CodigoError.de(4, 6);
    static final CodigoError EN_ENFRIAMIENTO = CodigoError.de(4, 11);

    private final Datos datos;
    private final FactorTotpRepositorio factores;
    private final AccesoRepositorio accesos;
    private final IntentosDeRotacionTotp intentos;
    private final EnrolarTotp enrolar;
    private final Reloj reloj;
    private final Duration enfriamientoDelFactor;

    public RotarTotp(
            Datos datos,
            FactorTotpRepositorio factores,
            AccesoRepositorio accesos,
            IntentosDeRotacionTotp intentos,
            EnrolarTotp enrolar,
            Reloj reloj,
            @Value("${aportaya.acceso.recuperacion.enfriamiento-factor:PT24H}") Duration enfriamientoDelFactor) {
        this.datos = datos;
        this.factores = factores;
        this.accesos = accesos;
        this.intentos = intentos;
        this.enrolar = enrolar;
        this.reloj = reloj;
        this.enfriamientoDelFactor = enfriamientoDelFactor;
    }

    @ConTurno(conexionesDeMas = 2)
    @Transactional
    public EnrolarTotp.Inicio iniciar(String codigoActual, ContextoSesion ctx) {
        return iniciar(codigoActual, ctx, "0.0.0.0", "rotacion-totp (sin HTTP)");
    }

    @ConTurno(conexionesDeMas = 2)
    @Transactional
    public EnrolarTotp.Inicio iniciar(String codigoActual, ContextoSesion ctx, String ip, String agente) {
        OffsetDateTime desde = reloj.ahora().atOffset(ZoneOffset.UTC).minus(enfriamientoDelFactor);
        datos.conContexto(ctx.comoSistema(), dsl -> {
            if (accesos.factorReinscritoDesde(dsl, ctx.usuarioId(), desde)) {
                throw new ErrorDeNegocio(
                        EN_ENFRIAMIENTO,
                        "Tu factor se acaba de reinscribir. Podés cambiarlo pasado el plazo de seguridad.");
            }
            if (!factores.tieneTotpConfirmado(dsl, ctx.usuarioId())) {
                throw new ErrorDeNegocio(
                        SIN_FACTOR, "Todavía no tenés un autenticador activo: activalo antes de cambiarlo.");
            }
            return null;
        });
        intentos.exigir(codigoActual, ctx, ip, agente);
        return datos.conContexto(ctx.comoSistema(), dsl -> enrolar.nuevoPendiente(dsl, ctx.usuarioId()));
    }
}
