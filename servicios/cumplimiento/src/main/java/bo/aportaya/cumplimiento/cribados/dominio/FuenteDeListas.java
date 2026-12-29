package bo.aportaya.cumplimiento.cribados.dominio;

/**
 * Puerto: las listas restrictivas vigentes para cotejar una contraparte (CU-143).
 *
 * <p>Hoy no existe la tabla de registros de las listas (solo {@code lista_restrictiva_externa} con sus versiones,
 * ambiguedad A2-11): hasta importar los datasets desde su fuente (regla 97.5.3) la implementacion es un DOBLE
 * DECLARADO (regla 65). Si las listas no estan disponibles, la implementacion lanza {@link ListasNoDisponibles} y el
 * cribado falla cerrado: nunca se da por limpia una contraparte que no se pudo cotejar.
 */
public interface FuenteDeListas {

    Cotejo.Instantanea vigentes();

    /** Las vigentes para cotejar a quien se consulta. A una fuente real no le cambia nada quien sea. */
    default Cotejo.Instantanea vigentesPara(NombreNormalizado consultado) {
        return vigentes();
    }

    /** {@code false}: en este ambiente no hay listas. */
    default boolean configurada() {
        return true;
    }

    /** Las listas no se pudieron leer: el cribado no se registra y el llamador reintenta. */
    final class ListasNoDisponibles extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public ListasNoDisponibles(String motivo) {
            super(motivo);
        }
    }
}
