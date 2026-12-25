package bo.aportaya.aportes.aplicacion;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.Optional;
import java.util.UUID;

/**
 * H3.S1.M4 · lo que el pago automatico de la cuota necesita de OTROS servicios y que este no puede leer (regla 98.1.1):
 * el saldo de la billetera de quien paga (dueño: {@code nucleo-financiero}, leido del mayor) y si el periodo de la cuota
 * sigue abierto (dueño: {@code grupos}). Vacio significa «el dueño no respondio»: NUNCA se lee como saldo cero ni como
 * periodo cerrado, y el trabajo no cobra nada con un dato que no pudo confirmar (falla cerrado).
 *
 * <p>Estado: contrato escrito y probado contra un doble en tres niveles; el adaptador por omision
 * ({@code DatosAjenosNoDisponibles}) responde vacio. Faltan los endpoints de los dueños y sus adaptadores con circuito.
 */
public interface DatosAjenosDelPagoAutomatico {

    /**
     * {@code false} si no hay nadie del otro lado: ninguna cuota se cobraria nunca. Entonces no se deja encender, y lo
     * encendido se apaga avisando ({@link ApagarPagosAutomaticos}). No es una bandera: lo dice el propio adaptador, asi que
     * nadie puede ofrecer el pago automatico sin haberlo conectado.
     */
    boolean conectado();

    /** Saldo disponible de la billetera del participante, o vacio si el mayor no respondio. */
    Optional<Dinero> saldoDeBilletera(UUID participanteId, Moneda moneda);

    /** {@code true}/{@code false} si grupos contesto, vacio si no. */
    Optional<Boolean> periodoAbierto(UUID periodoId);
}
