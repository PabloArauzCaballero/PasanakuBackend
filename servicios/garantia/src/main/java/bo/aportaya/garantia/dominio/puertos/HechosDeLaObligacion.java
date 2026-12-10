package bo.aportaya.garantia.dominio.puertos;

import bo.aportaya.plataforma.dominio.Dinero;
import java.util.UUID;

/**
 * El saldo pendiente y los dias de mora de una obligacion, dados por su dueno ({@code aportes}) y no por quien declara el
 * incumplimiento (H1.S2.M2, regla 98.1.1). Este servicio no lee el esquema de aportes ni le cree al cliente el importe.
 *
 * <p>Tres respuestas posibles, que quien declara trata distinto: hay hechos, la obligacion no existe (404 del dueno: se
 * rechaza el pedido) o no se pudo saber (red, timeout, circuito abierto, 5xx, cuerpo incoherente: se falla cerrado con 503).
 * Un dueno que no contesta jamas se lee como «cero dias» ni como «cero pesos».
 */
@FunctionalInterface
public interface HechosDeLaObligacion {

    Lectura de(UUID obligacionId);

    record Hechos(
            UUID obligacionId,
            UUID grupoId,
            UUID periodoId,
            UUID cupoId,
            UUID participanteId,
            Dinero saldoPendiente,
            int diasMora) {}

    /** Lo que se supo: los hechos, que la obligacion no existe, o nada. */
    record Lectura(Veredicto veredicto, Hechos hechos) {

        public enum Veredicto {
            HAY,
            NO_EXISTE,
            NO_SE_SABE
        }

        public static Lectura hay(Hechos hechos) {
            return new Lectura(Veredicto.HAY, hechos);
        }

        public static Lectura noExiste() {
            return new Lectura(Veredicto.NO_EXISTE, null);
        }

        public static Lectura noSeSabe() {
            return new Lectura(Veredicto.NO_SE_SABE, null);
        }
    }
}
