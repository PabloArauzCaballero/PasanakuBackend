package bo.aportaya.transparencia.dominio.puertos;

import bo.aportaya.transparencia.dominio.RachaDePuntualidad.Periodo;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * La puntualidad de cada participante en cada periodo de un ciclo cerrado (H3.S7.M3), tal como la tiene quien la sabe.
 *
 * <p>Contrato esperado del dueno (todavia no existe un endpoint que la exponga: aportes tiene los pagos y garantia los
 * expedientes): dado el grupo, la puntualidad de cada participante en cada periodo, con el atraso ya clasificado
 * (puntual, en proceso de expediente, o firme). Vacio = no se pudo saber (caido, timeout, 4xx/5xx, cuerpo ilegible,
 * ciclo sin cerrar): el logro no se otorga ni se niega, se reintenta. Nunca se supone puntual.
 *
 * <p>Hoy solo hay un DOBLE de este puerto en las pruebas (regla 65); el adaptador real queda pendiente.
 */
@FunctionalInterface
public interface PuntualidadDelCiclo {

    Optional<Map<UUID, List<Periodo>>> de(UUID grupoId);
}
