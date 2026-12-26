package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * El saldo de una billetera, con la hora del corte, de quien es y cuanto esta afectado a un pozo.
 *
 * <p>Devuelve tambien {@code alCorteDe} porque un saldo sin momento no se puede
 * comparar con nada: dos capturas distintas del mismo numero no dicen si algo se movio.
 *
 * <p>Los numeros salen del LIBRO (H2.S1.M5), no de la columna cache de la cuenta: ver
 * {@code CuentaBilleteraRepositorio}. {@code titularId} lo pide {@code inversiones} para comparar
 * la cuenta con la sesion, y {@code comprometidoEnPozos} es la parte del disponible que
 * {@code aportes} dice afectada a obligaciones (deuda vigente mas lo por aportar): no es un hecho
 * de este servicio, se pregunta, y se pregunta aca, antes y fuera de la transaccion de lectura.
 * Sin respuesta de {@code aportes} el campo se OMITE: el consumidor falla cerrado antes que
 * invertir plata que quiza es de un pozo.
 */
@Service
public class ConsultarSaldo {

    private final LecturaDeSaldo lectura;
    private final HechosDeOtrosServicios afuera;

    public ConsultarSaldo(LecturaDeSaldo lectura, HechosDeOtrosServicios afuera) {
        this.lectura = lectura;
        this.afuera = afuera;
    }

    public Salida ejecutar(UUID cuentaId, ContextoSesion ctx) {
        return ejecutar(cuentaId, ctx, false);
    }

    /** D2: {@code tienePermisoDelegado} sale del TOKEN ({@code BILLETERA_VER_TERCEROS}), nunca del cuerpo. */
    public Salida ejecutar(UUID cuentaId, ContextoSesion ctx, boolean tienePermisoDelegado) {
        return ejecutar(cuentaId, ctx, tienePermisoDelegado, null);
    }

    /** D9: {@code ipOrigen} es el origen de la peticion; la lectura de una cuenta ajena lo exige para dejar rastro. */
    public Salida ejecutar(UUID cuentaId, ContextoSesion ctx, boolean tienePermisoDelegado, String ipOrigen) {
        Salida propia = lectura.ejecutar(cuentaId, ctx, tienePermisoDelegado, ipOrigen);
        if (propia.titularId() == null) {
            // Una cuenta de grupo o de sistema no tiene un titular persona al que preguntarle.
            return propia;
        }
        Dinero comprometido = afuera.comprometidoEnPozos(
                        propia.titularId(), propia.disponible().moneda())
                .orElse(null);
        return new Salida(
                propia.cuentaId(),
                propia.disponible(),
                propia.retenido(),
                propia.alCorteDe(),
                propia.titularId(),
                comprometido,
                gastable(propia.disponible(), comprometido));
    }

    /**
     * Lo que dice el libro y nada mas: sin comprometido ni gastable, y sin salir a otros servicios. Lo usa {@code aportes}
     * antes de cobrar una cuota. Con el camino completo la cadena era aportes, nucleo y otra vez aportes, una llamada por
     * grupo de la persona: con 16 grupos tardaba unos 5 s y el pago se rechazaba con AP-CU21-15 (TEST, 2026-12-25).
     */
    public Salida soloLibro(UUID cuentaId, ContextoSesion ctx, boolean tienePermisoDelegado, String ipOrigen) {
        return lectura.ejecutar(cuentaId, ctx, tienePermisoDelegado, ipOrigen);
    }

    /**
     * F1.L6.M06 (DINERO-001, regla 91.1.5): lo gastable lo dice el servidor desde el libro. Sin comprometido
     * informado no hay nada que restar ({@code null}); con un comprometido mayor que el disponible el libro es
     * incoherente y NO se recorta a cero: se omite y el cliente muestra el estado de error.
     */
    static Dinero gastable(Dinero disponible, Dinero comprometido) {
        if (comprometido == null || comprometido.moneda() != disponible.moneda()) {
            return null;
        }
        if (comprometido.monto().compareTo(disponible.monto()) > 0) {
            return null;
        }
        return Dinero.de(disponible.monto().subtract(comprometido.monto()), disponible.moneda());
    }

    /**
     * @param titularId la persona dueña de la cuenta; {@code null} si es de un grupo o del sistema
     * @param comprometidoEnPozos {@code null} cuando {@code aportes} no lo informo
     */
    public record Salida(
            UUID cuentaId,
            Dinero disponible,
            Dinero retenido,
            OffsetDateTime alCorteDe,
            UUID titularId,
            Dinero comprometidoEnPozos,
            Dinero gastable) {

        /** La forma sin titular ni compromisos: lo que devolvia antes de H2.S1.M5. */
        public Salida(UUID cuentaId, Dinero disponible, Dinero retenido, OffsetDateTime alCorteDe) {
            this(cuentaId, disponible, retenido, alCorteDe, null, null, null);
        }

        /** Sin gastable: lo que se arma antes de preguntarle a {@code aportes}. */
        public Salida(
                UUID cuentaId,
                Dinero disponible,
                Dinero retenido,
                OffsetDateTime alCorteDe,
                UUID titularId,
                Dinero comprometidoEnPozos) {
            this(cuentaId, disponible, retenido, alCorteDe, titularId, comprometidoEnPozos, null);
        }
    }
}
