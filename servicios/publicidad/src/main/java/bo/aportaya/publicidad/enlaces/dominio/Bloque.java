package bo.aportaya.publicidad.enlaces.dominio;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Un bloque de una pagina de enlaces (CU-186): texto plano, nunca HTML. Solo un ENLACE lleva destino. */
public record Bloque(String tipo, String texto, String destino) {

    public static final String TITULO = "TITULO";
    public static final String TEXTO = "TEXTO";
    public static final String ENLACE = "ENLACE";
    public static final int BLOQUES_POR_PAGINA = 40;

    private static final int LARGO_CORTO = 80;
    private static final int LARGO_TEXTO = 500;

    /** El bloque que no se admite, con su lugar para poder marcarlo en el editor. */
    public static final class NoAdmitido extends Exception {
        private static final long serialVersionUID = 1L;
        private final int posicion;
        private final String razon;

        NoAdmitido(int posicion, String razon) {
            super(razon);
            this.posicion = posicion;
            this.razon = razon;
        }

        public int posicion() {
            return posicion;
        }

        public String razon() {
            return razon;
        }
    }

    /**
     * Sale del contenido, asi que un bloque igual conserva su identificador entre versiones y uno cambiado no hereda el
     * del anterior: un enlace tocado en una pagina vieja nunca lleva a otro destino.
     */
    public UUID identificador() {
        String contenido = String.join("\u0000", tipo, texto, destino == null ? "" : destino);
        return UUID.nameUUIDFromBytes(contenido.getBytes(StandardCharsets.UTF_8));
    }

    public boolean esEnlace() {
        return ENLACE.equals(tipo);
    }

    /** Los bloques limpios y con el destino ya interpretado (la misma regla que un enlace corto, R-ENL-02). */
    public static List<Bloque> validados(List<Bloque> bloques) throws NoAdmitido {
        if (bloques.size() > BLOQUES_POR_PAGINA) {
            throw new NoAdmitido(BLOQUES_POR_PAGINA, "DEMASIADOS_BLOQUES");
        }
        var salida = new ArrayList<Bloque>(bloques.size());
        for (int i = 0; i < bloques.size(); i++) {
            salida.add(validado(i, bloques.get(i)));
        }
        return List.copyOf(salida);
    }

    private static Bloque validado(int posicion, Bloque bloque) throws NoAdmitido {
        String texto = bloque.texto() == null ? "" : bloque.texto().strip();
        if (texto.isEmpty()) {
            throw new NoAdmitido(posicion, "TEXTO_VACIO");
        }
        if (texto.length() > (TEXTO.equals(bloque.tipo()) ? LARGO_TEXTO : LARGO_CORTO)) {
            throw new NoAdmitido(posicion, "TEXTO_LARGO");
        }
        if (!bloque.esEnlace()) {
            if (bloque.destino() != null && !bloque.destino().isBlank()) {
                throw new NoAdmitido(posicion, "DESTINO_SOBRA");
            }
            return new Bloque(bloque.tipo(), texto, null);
        }
        try {
            String destino = bloque.destino() == null ? null : bloque.destino().strip();
            return new Bloque(ENLACE, texto, DestinoDeEnlace.de(destino).url());
        } catch (DestinoDeEnlace.NoAdmitido rechazado) {
            throw new NoAdmitido(posicion, rechazado.razon().name());
        }
    }
}
