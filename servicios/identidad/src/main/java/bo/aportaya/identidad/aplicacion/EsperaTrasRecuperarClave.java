package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * CU-09 §5 · recuperar la clave y vaciar la cuenta en el mismo rato es el fraude mas comun: durante el plazo no se firma
 * el segundo factor de NINGUN acto de la persona (retirar, transferir, pagar un QR, comprar, cambiar la cuenta de cobro),
 * ni se enrola o cambia el autenticador (con uno nuevo la espera no serviria de nada).
 *
 * <p>Se nombra lo unico que no se frena, y no lo que si: un proposito nuevo nace frenado. {@code ADMIN} es la firma del
 * operador, que no recupera por esta via. Pagar la cuota propia no pide esta firma y sigue disponible: frenarla haria caer
 * en mora a quien solo olvido su clave. El rechazo dice desde cuando ({@code detalle.habilitadoDesde}).
 */
@Component
public class EsperaTrasRecuperarClave {

    static final Set<String> SIN_FRENO = Set.of("ADMIN");
    private static final bo.aportaya.identidad.infraestructura.RetencionPorRecuperacionRepositorio RETENCION =
            new bo.aportaya.identidad.infraestructura.RetencionPorRecuperacionRepositorio();

    private static final bo.aportaya.identidad.infraestructura.CorreoDelPerfilRepositorio CORREOS =
            new bo.aportaya.identidad.infraestructura.CorreoDelPerfilRepositorio();

    private final AccesoRepositorio accesos;
    private final Reloj reloj;
    private final Duration plazo;

    public EsperaTrasRecuperarClave(
            AccesoRepositorio accesos,
            Reloj reloj,
            @Value("${aportaya.acceso.recuperacion.enfriamiento-factor:PT24H}") Duration plazo) {
        this.accesos = accesos;
        this.reloj = reloj;
        this.plazo = plazo;
    }

    /** Para el autenticador: {@code dsl} ya corre como sistema. */
    void exigirCumplida(DSLContext dsl, UUID persona) {
        exigirCumplida(dsl, accesos, persona, plazo, reloj.ahora());
    }

    static void exigirCumplida(
            Datos datos,
            AccesoRepositorio accesos,
            String proposito,
            Duration plazo,
            Instant ahora,
            ContextoSesion ctx) {
        // Como sistema: la decision no puede depender de lo que la persona alcanza a ver de sus propios codigos.
        datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> {
                    FirmaSegunLaCuenta.exigir(dsl, accesos, ctx.usuarioId());
                    if (!SIN_FRENO.contains(proposito)) {
                        exigirCumplida(dsl, accesos, ctx.usuarioId(), plazo, ahora);
                    }
                    return null;
                }));
    }

    private static void exigirCumplida(
            DSLContext dsl, AccesoRepositorio accesos, UUID persona, Duration plazo, Instant ahora) {
        RETENCION.hasta(dsl, persona, ahora.atOffset(ZoneOffset.UTC)).ifPresent(hasta -> {
            throw enEspera("Por seguridad, esto queda en pausa mientras el equipo revisa tu cuenta.", hasta);
        });
        // CU-09 §6: el codigo para confirmar actos con plata llega al correo. Recien cambiado, tambien espera.
        CORREOS.ultimoCambioDesde(dsl, persona, ahora.atOffset(ZoneOffset.UTC).minus(plazo))
                .ifPresent(cambio -> {
                    throw enEspera(
                            "Cambiaste tu correo hace poco. Por seguridad, esto se habilita pasado el plazo.",
                            cambio.plus(plazo));
                });
        var recuperada = accesos.ultimaRecuperacionDeClaveDesde(
                dsl, persona, ahora.atOffset(ZoneOffset.UTC).minus(plazo));
        if (recuperada.isEmpty()) {
            return;
        }
        throw enEspera(
                "Cambiaste tu clave hace poco. Por seguridad, esto se habilita pasado el plazo.",
                recuperada.get().plus(plazo));
    }

    private static ErrorDeNegocio enEspera(String mensaje, java.time.OffsetDateTime hasta) {
        return new ErrorDeNegocio(
                CodigoError.de(9, 14),
                mensaje,
                Map.of(
                        "habilitadoDesde",
                        hasta.withOffsetSameInstant(ZoneOffset.UTC).toString()));
    }
}
