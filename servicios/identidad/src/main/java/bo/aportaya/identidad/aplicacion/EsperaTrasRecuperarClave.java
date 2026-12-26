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
import java.util.Optional;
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
 * operador, que no recupera por esta via. {@code PAGO_CUOTA} se firma pero MARCADO: la evidencia dice cuando se recupero la
 * clave y {@code aportes} solo la acepta para un grupo en el que la persona ya estaba. Frenarla del todo haria caer en mora a
 * quien solo olvido su clave; dejarla sin marca permitiria sacar plata hacia un grupo recien tomado. El rechazo dice desde
 * cuando ({@code detalle.habilitadoDesde}).
 */
@Component
public class EsperaTrasRecuperarClave {

    static final Set<String> SIN_FRENO = Set.of("ADMIN");

    /** Se firman dentro del plazo, y la evidencia lo dice: decide el servicio que ejecuta el acto. */
    static final Set<String> CON_MARCA = Set.of("PAGO_CUOTA");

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

    /** Vacio si no hay espera; con valor, solo para {@link #CON_MARCA}: la recuperacion que la evidencia tiene que decir. */
    static Optional<Instant> exigirCumplida(
            Datos datos,
            AccesoRepositorio accesos,
            String proposito,
            Duration plazo,
            Instant ahora,
            ContextoSesion ctx) {
        // Como sistema: la decision no puede depender de lo que la persona alcanza a ver de sus propios codigos.
        return datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> {
                    FirmaSegunLaCuenta.exigir(dsl, accesos, ctx.usuarioId(), proposito);
                    if (SIN_FRENO.contains(proposito)) {
                        return Optional.empty();
                    }
                    if (CON_MARCA.contains(proposito)) {
                        return accesos.primeraRecuperacionDeClaveDesde(
                                        dsl,
                                        ctx.usuarioId(),
                                        ahora.atOffset(ZoneOffset.UTC).minus(plazo))
                                .map(java.time.OffsetDateTime::toInstant);
                    }
                    exigirCumplida(dsl, accesos, ctx.usuarioId(), plazo, ahora);
                    return Optional.empty();
                }));
    }

    private static void exigirCumplida(
            DSLContext dsl, AccesoRepositorio accesos, UUID persona, Duration plazo, Instant ahora) {
        var recuperada = accesos.ultimaRecuperacionDeClaveDesde(
                dsl, persona, ahora.atOffset(ZoneOffset.UTC).minus(plazo));
        if (recuperada.isEmpty()) {
            return;
        }
        String habilitado = recuperada
                .get()
                .plus(plazo)
                .withOffsetSameInstant(ZoneOffset.UTC)
                .toString();
        throw new ErrorDeNegocio(
                CodigoError.de(9, 14),
                "Cambiaste tu clave hace poco. Por seguridad, esto se habilita pasado el plazo.",
                Map.of("habilitadoDesde", habilitado));
    }
}
