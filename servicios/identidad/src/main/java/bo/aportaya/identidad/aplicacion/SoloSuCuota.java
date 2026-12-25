package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.security.access.AccessDeniedException;

/**
 * CU-134 (D-6, D-10) · con la cuenta suspendida la persona sigue pagando su cuota, y para eso firma. No firma nada mas: ni
 * retirar, ni transferir, ni cambiar donde cobra. Se nombra lo unico que puede: un proposito nuevo nace cerrado.
 *
 * <p>Mira el estado de la cuenta y no el alcance de la sesion, al pedir el codigo y otra vez al usarlo: ni un acceso emitido
 * antes de la suspension ni un desafio que ya estaba abierto firman otra cosa.
 */
final class SoloSuCuota {

    private static final Set<String> PUEDE = Set.of("PAGO_CUOTA");

    private SoloSuCuota() {}

    static void exigir(DSLContext dsl, AccesoRepositorio accesos, UUID persona, String proposito) {
        if (!PUEDE.contains(proposito) && accesos.cuentaSuspendida(dsl, persona)) {
            throw new AccessDeniedException("cuenta suspendida: solo confirma el pago de su cuota");
        }
    }
}
