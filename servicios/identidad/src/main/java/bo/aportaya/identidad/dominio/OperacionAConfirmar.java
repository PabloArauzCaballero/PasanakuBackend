package bo.aportaya.identidad.dominio;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Para que se pidio un codigo: el proposito y la huella de lo que la persona ve en pantalla. Se guarda con el codigo y se exige
 * igual al presentarlo, asi que un codigo confirma solo aquello para lo que salio.
 *
 * <p>La huella es SHA-256 en hexadecimal minuscula: no lleva cuentas ni importes legibles a la fila del codigo.
 */
public record OperacionAConfirmar(String proposito, String huella) {

    /** Entrar a la cuenta. No es una operacion: su codigo no confirma ninguna, ni el de una operacion abre la sesion. */
    public static final OperacionAConfirmar INGRESO = new OperacionAConfirmar("INGRESO", huellaDe(List.of("INGRESO")));

    public OperacionAConfirmar {
        if (proposito == null || proposito.isBlank() || huella == null || huella.length() != 64) {
            throw new IllegalArgumentException("una operacion a confirmar lleva su proposito y su huella");
        }
    }

    /**
     * La de un desafio de step-up, con lo que la evidencia va a firmar. Se arma igual al abrirlo y al verificarlo.
     *
     * @param atadura nula si no es una firma de operador atada.
     * @param sesion la sesion con que se pide: el codigo se presenta en la misma. Renovarla no la cambia; volver a entrar, si.
     * @param huellaDeLigadura nula si no es una operacion de una persona ligada a su cuenta, destino, monto y clave.
     */
    public static OperacionAConfirmar de(
            String proposito, AtaduraDeEvidencia atadura, String huellaDeLigadura, UUID sesion) {
        Stream<Object> partes = atadura == null
                ? Stream.of(proposito, "sin-atadura", texto(huellaDeLigadura), texto(sesion))
                : Stream.of(
                        proposito,
                        atadura.audiencia(),
                        atadura.acto(),
                        texto(atadura.recurso()),
                        texto(atadura.montoFirmado()),
                        texto(atadura.moneda()),
                        texto(huellaDeLigadura),
                        texto(sesion));
        return new OperacionAConfirmar(
                proposito, huellaDe(partes.map(Object::toString).toList()));
    }

    /** Los codigos para entrar y los de una operacion van por separado: ni se reemplazan ni se hacen esperar entre si. */
    public boolean esIngreso() {
        return INGRESO.proposito().equals(proposito);
    }

    private static String texto(Object valor) {
        return valor == null ? "" : valor.toString();
    }

    /** Cada parte va con su largo: dos listas distintas nunca dan el mismo texto. */
    private static String huellaDe(List<String> partes) {
        String canonico = partes.stream().map(p -> p.length() + ":" + p).collect(Collectors.joining("|"));
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(canonico.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException imposible) {
            throw new IllegalStateException("SHA-256 no disponible", imposible);
        }
    }
}
