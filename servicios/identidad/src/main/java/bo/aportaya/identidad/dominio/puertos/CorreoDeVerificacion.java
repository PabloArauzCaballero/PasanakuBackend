package bo.aportaya.identidad.dominio.puertos;

import java.time.Duration;

/** Canal que entrega por correo un codigo de un solo uso. */
public interface CorreoDeVerificacion {

    /** El codigo que confirma el correo durante el alta. */
    void enviarCodigo(String destino, String codigo, Duration vigencia);

    /** El codigo del segundo factor al iniciar sesion. Mismo canal, otro texto. */
    void enviarCodigoDeAcceso(String destino, String codigo, Duration vigencia);

    /**
     * El codigo con que la persona confirma un acto con su sesion abierta. El correo dice que acto es ({@code proposito}), para
     * que quien no lo pidio lo note; nunca la cuenta, el destino ni el importe.
     */
    void enviarCodigoParaConfirmar(String destino, String codigo, Duration vigencia, String proposito);

    /** El codigo con que la persona elige una clave nueva (CU-09 §4). Un canal que no lo implementa falla: no manda otro texto. */
    default void enviarCodigoDeClaveOlvidada(String destino, String codigo, Duration vigencia) {
        throw new UnsupportedOperationException("Este canal no manda codigos de recuperacion de clave");
    }
}
