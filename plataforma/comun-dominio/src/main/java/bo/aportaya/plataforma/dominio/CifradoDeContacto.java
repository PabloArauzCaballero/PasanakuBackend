package bo.aportaya.plataforma.dominio;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Cifra el correo de una persona para pasarlo de un servicio a otro: AES-256-GCM con el id de la persona y la version de la
 * llave como dato asociado. Un texto copiado al mensaje de otra persona no se puede descifrar.
 *
 * <p>Llaves: {@code <version>:<llave>[,<version>:<llave>...]}, las mismas en los dos servicios. Se cifra con la vigente y se
 * descifra con la del mensaje, asi que se rota sin perder los que estan en camino. Sin llaves queda apagado.
 */
public final class CifradoDeContacto {

    static final int LARGO_MINIMO = 32;

    /** Lo que viaja: el texto y con que llave se cifro. */
    public record Cifrado(int version, String texto) {}

    private final Map<Integer, String> llaves = new HashMap<>();
    private final int vigente;

    public CifradoDeContacto(String configuradas, String versionVigente) {
        if (configuradas == null || configuradas.isBlank()) {
            this.vigente = 0;
            return;
        }
        for (String par : configuradas.split(",")) {
            String[] partes = par.strip().split(":", 2);
            if (partes.length != 2 || partes[1].strip().length() < LARGO_MINIMO) {
                // Sin decir cual es la llave.
                throw new IllegalStateException(
                        "CONTACTO_LLAVES: cada entrada es <version>:<llave de " + LARGO_MINIMO + " caracteres o mas>");
            }
            if (llaves.put(version(partes[0]), partes[1].strip()) != null) {
                throw new IllegalStateException("CONTACTO_LLAVES: version repetida");
            }
        }
        this.vigente = version(versionVigente == null ? "" : versionVigente);
        if (!llaves.containsKey(vigente)) {
            throw new IllegalStateException("CONTACTO_LLAVE_VIGENTE no esta en CONTACTO_LLAVES");
        }
    }

    public boolean encendido() {
        return !llaves.isEmpty();
    }

    public Cifrado cifrar(UUID persona, String correo) {
        if (!encendido()) {
            throw new IllegalStateException("Falta CONTACTO_LLAVES");
        }
        String normal = correo.strip().toLowerCase(Locale.ROOT);
        return new Cifrado(vigente, CifradorSimetrico.cifrar(normal, llaves.get(vigente), asociado(persona, vigente)));
    }

    public String descifrar(UUID persona, Cifrado cifrado) {
        String llave = llaves.get(cifrado.version());
        if (llave == null) {
            throw new IllegalStateException(
                    "Falta la version " + cifrado.version() + " en CONTACTO_LLAVES para leer un correo de contacto");
        }
        return CifradorSimetrico.descifrar(cifrado.texto(), llave, asociado(persona, cifrado.version()));
    }

    private static String asociado(UUID persona, int version) {
        return "contacto:" + version + ":" + persona;
    }

    private static int version(String texto) {
        try {
            int v = Integer.parseInt(texto.strip());
            if (v >= 1) {
                return v;
            }
        } catch (NumberFormatException noEsNumero) {
            // cae al error de abajo
        }
        throw new IllegalStateException("CONTACTO_LLAVES y CONTACTO_LLAVE_VIGENTE: la version es un entero desde 1");
    }
}
