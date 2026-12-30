package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.Ajenos;
import bo.aportaya.nucleofinanciero.dominio.puertos.PertenenciaAGrupos;
import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios;
import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios.NoRepresenta;
import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios.NoVerificable;
import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios.Representa;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * R-BIL-46 · si alguna de estas personas pertenece a un negocio o a un grupo con billetera en la operacion. Lo saben {@code
 * publicidad} y {@code grupos}, y se les pregunta ANTES de abrir la transaccion de base (invariante 6). En el negocio cuenta
 * cualquier rol: quien atiende la caja tambien se beneficia. Sin respuesta, la operacion no se hace.
 */
@Component
public class InteresEnLaBilletera {

    private static final Logger BITACORA = LoggerFactory.getLogger(InteresEnLaBilletera.class);

    private final CU14ReversarTransaccion cu14;
    private final CU14RechazarReverso solicitudes;
    private final ReversaDirecta directa;
    private final CU17BloquearPorAutoridad cu17;
    private final RepresentacionDeSocios representacion;
    private final PertenenciaAGrupos pertenencia;
    private final FrenoDelNegocio freno;
    private final LiberarDevolucion permiso;

    public InteresEnLaBilletera(
            CU14ReversarTransaccion cu14,
            CU14RechazarReverso solicitudes,
            ReversaDirecta directa,
            CU17BloquearPorAutoridad cu17,
            RepresentacionDeSocios representacion,
            PertenenciaAGrupos pertenencia,
            FrenoDelNegocio freno,
            LiberarDevolucion permiso) {
        this.permiso = permiso;
        this.cu14 = cu14;
        this.solicitudes = solicitudes;
        this.directa = directa;
        this.cu17 = cu17;
        this.representacion = representacion;
        this.pertenencia = pertenencia;
        this.freno = freno;
    }

    /** Los negocios y grupos de la transaccion, comprobado que no son de ninguna de las personas; si lo son, el rechazo. */
    public Ajenos ajenosAlReverso(UUID transaccionId, Set<UUID> personas, ContextoSesion ctx) {
        return comprobar(cu14.porComprobar(transaccionId, ctx), personas, SinInteres.EN_EL_REVERSO);
    }

    /** Antes de pedir: que esa transaccion se reverse a mano, y que quien la pide no tenga parte. */
    public Ajenos antesDePedir(UUID transaccionId, ContextoSesion ctx) {
        directa.exigirPermitida(transaccionId, ctx);
        return ajenosAlReverso(transaccionId, Set.of(ctx.usuarioId()), ctx);
    }

    /**
     * Antes de autorizar. Primero quien autoriza: alguien con parte no hace caducar la solicitud de otro. Despues quien la
     * pidio: si tiene parte, la solicitud caduca en su propia transaccion y hay que pedirla de nuevo (AP-CU14-10). Si no se
     * puede saber, no caduca nada: AP-CU14-09, y se reintenta.
     */
    public Ajenos antesDeAutorizar(UUID solicitudId, UUID transaccionId, UUID solicitante, ContextoSesion ctx) {
        directa.exigirPermitida(transaccionId, ctx);
        if (solicitudes.esTitular(transaccionId, ctx.usuarioId(), ctx)) {
            throw SinInteres.EN_EL_REVERSO.loTiene();
        }
        Ajenos ajenos = ajenosAlReverso(transaccionId, Set.of(ctx.usuarioId()), ctx);
        if (tieneParte(transaccionId, solicitante, ctx) && solicitudes.caducar(solicitudId, ctx)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(14, 10),
                    "Quien pidio este reverso tiene parte en la operacion: la solicitud caduco. Pedi el reverso de nuevo.");
        }
        sabidoElFreno(cu14.negociosQueDevuelven(transaccionId, ctx), ctx);
        permiso.exigirFirmasAjenas(solicitudId, ctx);
        return ajenos;
    }

    /** Condicion 84: si un negocio de la operacion esta frenado y su aviso no llego, se sabe preguntando. Sin saberlo, no sale. */
    private void sabidoElFreno(Set<UUID> devuelven, ContextoSesion ctx) {
        for (UUID negocio : devuelven) {
            if (!freno.refrescar(negocio, ctx)) {
                throw new ServicioNoDisponible(
                        CodigoError.de(14, 18),
                        "No pudimos procesar la devolucion. No se movio nada: proba de nuevo.",
                        30);
            }
        }
    }

    private boolean tieneParte(UUID transaccionId, UUID persona, ContextoSesion ctx) {
        if (solicitudes.esTitular(transaccionId, persona, ctx)) {
            return true;
        }
        try {
            ajenosAlReverso(transaccionId, Set.of(persona), ctx);
            return false;
        } catch (ErrorDeNegocio motivo) {
            if (SinInteres.EN_EL_REVERSO.esPorTenerParte(motivo)) {
                return true;
            }
            throw motivo;
        }
    }

    /** El negocio o el grupo de la billetera bloqueada, comprobado que no es de quien levanta. */
    public Ajenos ajenosAlBloqueo(UUID bloqueoId, UUID levanta, ContextoSesion ctx) {
        return comprobar(cu17.porComprobar(bloqueoId, ctx), Set.of(levanta), SinInteres.EN_EL_BLOQUEO);
    }

    /** Antes de contestar por el banco de prueba el retiro de un negocio: que quien contesta no sea de ese negocio. */
    public void exigirNegocioAjenoAlSimular(UUID negocio, UUID operador) {
        exigirNegocioAjeno(negocio, operador, SinInteres.AL_SIMULAR_UN_RETIRO);
    }

    /**
     * De esos negocios, los que la persona representa HOY. Si no se puede saber se rechaza: mostrar u ocultar a ciegas seria
     * peor que reintentar.
     */
    public Set<UUID> representadosHoy(Set<UUID> negocios, UUID persona) {
        return negocios.stream()
                .filter(negocio -> {
                    try {
                        exigirNegocioAjeno(negocio, persona, SinInteres.EN_EL_REVERSO);
                        return false;
                    } catch (ErrorDeNegocio motivo) {
                        if (SinInteres.EN_EL_REVERSO.esPorTenerParte(motivo)) {
                            return true;
                        }
                        throw motivo;
                    }
                })
                .collect(Collectors.toSet());
    }

    private Ajenos comprobar(Ajenos de, Set<UUID> personas, SinInteres regla) {
        for (UUID persona : personas) {
            de.negocios().forEach(negocio -> exigirNegocioAjeno(negocio, persona, regla));
            de.grupos().forEach(grupo -> exigirGrupoAjeno(grupo, persona, regla));
        }
        return de;
    }

    private void exigirNegocioAjeno(UUID negocio, UUID persona, SinInteres regla) {
        RepresentacionDeSocios.Veredicto veredicto;
        try {
            veredicto = representacion.consultar(negocio, persona);
        } catch (RuntimeException sinRespuesta) {
            veredicto = new NoVerificable(sinRespuesta.getClass().getSimpleName());
        }
        switch (veredicto) {
            case NoRepresenta ajeno -> {}
            case Representa miembro -> throw regla.loTiene();
            case NoVerificable nv -> {
                BITACORA.warn("negocio sin comprobar socio={} causa={}", negocio, nv.causa());
                throw regla.noSeSabe();
            }
        }
    }

    private void exigirGrupoAjeno(UUID grupo, UUID persona, SinInteres regla) {
        Optional<Boolean> pertenece = pertenencia.pertenece(grupo, persona);
        if (pertenece.isEmpty()) {
            BITACORA.warn("grupo sin comprobar grupo={}", grupo);
            throw regla.noSeSabe();
        }
        if (pertenece.get()) {
            throw regla.loTiene();
        }
    }
}
