package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.dominio.BeneficioPorNivel;
import bo.aportaya.garantia.dominio.puertos.NivelDelParticipante;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * H3.S7.M2 · El porcentaje de aporte al fondo que le toca a una persona en un ciclo.
 *
 * <p>Se mide con el nivel que la persona tenia <b>al iniciar el ciclo</b>: subir de nivel a mitad del ciclo no cambia
 * lo que se le cobra ese ciclo, cambia el siguiente. Sin ese corte, el porcentaje de un ciclo ya en marcha se movería
 * bajo los pies de quien ya pago parte.
 *
 * <p>Falla cerrado: si {@code transparencia} no contesta (nivel vacio) o el nivel no tiene porcentaje cargado, lanza y
 * no devuelve ninguno. La tabla llega como proveedor para leerla en el momento (el registro central la puede cambiar
 * sin reiniciar).
 */
public class PorcentajeDelFondoDelCiclo {

    /** «No se pudo saber el nivel»: no se cobra un porcentaje supuesto. */
    public static final class NivelDesconocido extends IllegalStateException {
        private static final long serialVersionUID = 1L;

        public NivelDesconocido(UUID usuarioId, OffsetDateTime instante) {
            super("No se pudo saber el nivel de puntualidad al " + instante + " (participante " + usuarioId
                    + "): no se calcula el aporte al fondo con un nivel supuesto.");
        }
    }

    private final NivelDelParticipante niveles;
    private final Supplier<Map<String, BigDecimal>> tabla;

    public PorcentajeDelFondoDelCiclo(NivelDelParticipante niveles, Supplier<Map<String, BigDecimal>> tabla) {
        this.niveles = niveles;
        this.tabla = tabla;
    }

    public BigDecimal para(UUID usuarioId, OffsetDateTime inicioDelCiclo) {
        String nivel = niveles.nivelAl(usuarioId, inicioDelCiclo)
                .orElseThrow(() -> new NivelDesconocido(usuarioId, inicioDelCiclo));
        return BeneficioPorNivel.porcentajeDelFondo(tabla.get(), nivel);
    }
}
