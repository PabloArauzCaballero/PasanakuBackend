package bo.aportaya.plataforma.mensajeria;

/** Lo que el {@link Relevo} pregunta antes de tomar filas: sin broker no se toma nada ni se gasta un intento. */
public interface BrokerDisponible {

    /** Barato: la ultima respuesta conocida; solo vuelve a sondear si la ultima fue «no» y ya toco. */
    boolean disponible();

    /** Sondea AHORA. Lo usa quien acaba de ver fallar una publicacion, para saber si fue el broker o el mensaje. */
    boolean comprobar();

    /** Para las pruebas que arman un {@link Relevo} a mano. */
    BrokerDisponible SIEMPRE = new BrokerDisponible() {
        @Override
        public boolean disponible() {
            return true;
        }

        @Override
        public boolean comprobar() {
            return true;
        }
    };
}
