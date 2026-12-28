package bo.aportaya.cumplimiento.cribados.dominio;

/** Lo que el cribado de personas necesita de otros servicios. */
public final class FuentesDelCribado {

    private FuentesDelCribado() {}

    /** Un servicio no contesto: el cribado queda pendiente y se reintenta. El motivo no lleva datos de personas. */
    public static final class NoDisponible extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public NoDisponible(String motivo) {
            super(motivo);
        }
    }
}
