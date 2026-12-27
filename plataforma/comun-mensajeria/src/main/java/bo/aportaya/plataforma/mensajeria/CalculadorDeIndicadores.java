package bo.aportaya.plataforma.mensajeria;

import bo.aportaya.plataforma.dominio.Indicador;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import java.util.List;
import org.jooq.DSLContext;

/**
 * Tableros (CU-98) · lo unico que un servicio dueño escribe para publicar sus indicadores: como se calculan sobre SUS
 * datos. El disparo diario, el relleno, la transaccion, el contexto de sistema y el outbox los pone
 * {@link PublicacionDeIndicadores}, una sola vez para todos.
 */
public interface CalculadorDeIndicadores {

    /**
     * Un indicador calculado con el nombre que vera el tablero (hasta 80 caracteres).
     *
     * @param personas quienes hay detras; {@code null} si no se contaron, y entonces {@code auditoria} no lo muestra si el
     *     indicador tiene un minimo
     */
    record Calculado(
            Indicador indicador, String nombre, boolean reconstruible, PersonasDetras personas, boolean soloLibro) {

        /** Uno que no se corrige: una foto del momento, o una fuente que con los dias pierde detalle. */
        public Calculado(Indicador indicador, String nombre) {
            this(indicador, nombre, false, null, false);
        }

        /**
         * Volver a calcular el periodo mañana da el valor VERDADERO de ese periodo, asi que si cambio hay que corregirlo
         * (una recarga reversada despues del cierre). Ante la duda, no: una foto recalculada mas tarde no es una correccion.
         */
        public static Calculado reconstruible(Indicador indicador, String nombre) {
            return new Calculado(indicador, nombre, true, null, false);
        }

        public Calculado con(PersonasDetras detras) {
            return new Calculado(indicador, nombre, reconstruible, detras, soloLibro);
        }

        /** Combina saldos: conociendo uno se despeja el otro. Lo ve solo quien ya ve cada movimiento en el libro. */
        public Calculado soloParaElLibro() {
            return new Calculado(indicador, nombre, reconstruible, personas, true);
        }
    }

    /**
     * Dias que tienen que pasar desde el cierre de un periodo para poder medirlo (0: al dia siguiente). El trabajo diario
     * vuelve a mirar, con ese atraso, la misma ventana de recuperacion.
     */
    default int diasDeMaduracion() {
        return 0;
    }

    /** Corre dentro de una transaccion con contexto de sistema. No publica: devuelve lo calculado. */
    List<Calculado> calcular(DSLContext dsl, PeriodoDeTablero periodo);
}
