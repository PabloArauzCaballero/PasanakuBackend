package bo.aportaya.grupos.aplicacion;

import bo.aportaya.grupos.dominio.TipoDeAcuerdo;
import bo.aportaya.grupos.dominio.TraspasoAdmisible;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Lo que un grupo todavia no puede hacer (condicion 185). Dos interruptores separados, los dos apagados:
 *
 * <ul>
 *   <li><b>Disolucion</b>: la misma variable que apaga CU-66 y CU-67 en {@code garantia}. Votar algo que despues se
 *       rechaza es prometer lo que no pasa.
 *   <li><b>Traspaso de cupo</b> (CU-64): cambia quien cobra el turno y nadie lo recorrio contra quien paga.
 * </ul>
 *
 * <p>Solo el texto {@code true} enciende: si la variable falta, esta vacia o mal escrita, queda apagado. El arranque
 * deja dicho como quedo cada uno.
 */
@Component
public class InterruptoresDeGrupos {

    private static final Logger BITACORA = LoggerFactory.getLogger(InterruptoresDeGrupos.class);

    private final boolean disolucion;
    private final boolean traspaso;

    public InterruptoresDeGrupos(
            @Value("${aportaya.grupos.reemplazo-y-disolucion.habilitado:false}") String disolucion,
            @Value("${aportaya.grupos.traspaso-de-cupo.habilitado:false}") String traspaso) {
        this.disolucion = "true".equalsIgnoreCase(disolucion.strip());
        this.traspaso = "true".equalsIgnoreCase(traspaso.strip());
        BITACORA.info("REEMPLAZO_Y_DISOLUCION_HABILITADO={} en grupos", this.disolucion);
        BITACORA.info("TRASPASO_DE_CUPO_HABILITADO={} en grupos", this.traspaso);
    }

    boolean traspasoHabilitado() {
        return traspaso;
    }

    /** Proponer o votar. Cancelar una votacion abierta no pasa por aca. */
    void exigir(TipoDeAcuerdo tipo) {
        if (tipo == TipoDeAcuerdo.DISOLUCION_ANTICIPADA && !disolucion) {
            throw new ErrorDeNegocio(
                    CodigoError.de(63, 7), "Todavía no está disponible disolver un grupo. No cambió nada.");
        }
        if (tipo == TipoDeAcuerdo.ADMISION_REEMPLAZO && !traspaso) {
            throw new ErrorDeNegocio(CodigoError.de(63, 9), TraspasoAdmisible.Motivo.NO_DISPONIBLE.mensaje());
        }
    }

    void exigirTraspaso() {
        if (!traspaso) {
            throw ErroresDelTraspaso.de(TraspasoAdmisible.Motivo.NO_DISPONIBLE);
        }
    }
}
