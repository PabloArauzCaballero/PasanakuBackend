package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.PuedeAutenticarse;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.plataforma.web.seguridad.SesionRestringida;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.security.access.AccessDeniedException;

/**
 * CU-134 (D-6, D-10) · que se puede firmar segun el estado de la cuenta: habilitada, todo; {@code SUSPENDIDO}, solo el pago de
 * su cuota; cualquier otro estado, nada. Las dos listas nombran lo permitido: un estado o un proposito nuevo nace cerrado.
 *
 * <p>Vale para todos los propositos, tambien la firma del operador. Mira el estado en la base y no el alcance de la sesion, al
 * pedir el codigo y otra vez al usarlo: ni un acceso ni un desafio de antes del cambio firman lo que hoy no se puede.
 */
final class FirmaSegunLaCuenta {

    private static final Set<String> CON_LA_CUENTA_SUSPENDIDA = Set.of("PAGO_CUOTA");

    private FirmaSegunLaCuenta() {}

    static void exigir(DSLContext dsl, AccesoRepositorio accesos, UUID persona, String proposito) {
        var estado = accesos.estadoDeLaCuenta(dsl, persona);
        if (PuedeAutenticarse.segun(estado)) {
            return;
        }
        if (estado.filter("SUSPENDIDO"::equals).isEmpty()) {
            throw new AccessDeniedException("la cuenta no esta habilitada: no firma nada");
        }
        if (!CON_LA_CUENTA_SUSPENDIDA.contains(proposito)) {
            throw new SesionRestringida("cuenta suspendida: solo confirma el pago de su cuota");
        }
    }
}
