package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.Ajenos;
import bo.aportaya.nucleofinanciero.dominio.puertos.PertenenciaAGrupos;
import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios;
import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios.NoRepresenta;
import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios.NoVerificable;
import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios.Representa;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * R-BIL-41 · si alguna de estas personas pertenece a un negocio o a un grupo con billetera en la operacion. Lo saben {@code
 * publicidad} y {@code grupos}, y se les pregunta ANTES de abrir la transaccion de base (invariante 6). En el negocio cuenta
 * cualquier rol: quien atiende la caja tambien se beneficia. Sin respuesta, la operacion no se hace.
 */
@Component
public class InteresEnLaBilletera {

    private static final Logger BITACORA = LoggerFactory.getLogger(InteresEnLaBilletera.class);

    private final CU14ReversarTransaccion cu14;
    private final CU17BloquearPorAutoridad cu17;
    private final RepresentacionDeSocios representacion;
    private final PertenenciaAGrupos pertenencia;

    public InteresEnLaBilletera(
            CU14ReversarTransaccion cu14,
            CU17BloquearPorAutoridad cu17,
            RepresentacionDeSocios representacion,
            PertenenciaAGrupos pertenencia) {
        this.cu14 = cu14;
        this.cu17 = cu17;
        this.representacion = representacion;
        this.pertenencia = pertenencia;
    }

    /** Los negocios y grupos de la transaccion, comprobado que no son de ninguna de las personas; si lo son, el rechazo. */
    public Ajenos ajenosAlReverso(UUID transaccionId, Set<UUID> personas, ContextoSesion ctx) {
        return comprobar(cu14.porComprobar(transaccionId, ctx), personas, SinInteres.EN_EL_REVERSO);
    }

    /** El negocio o el grupo de la billetera bloqueada, comprobado que no es de quien levanta. */
    public Ajenos ajenosAlBloqueo(UUID bloqueoId, UUID levanta, ContextoSesion ctx) {
        return comprobar(cu17.porComprobar(bloqueoId, ctx), Set.of(levanta), SinInteres.EN_EL_BLOQUEO);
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
