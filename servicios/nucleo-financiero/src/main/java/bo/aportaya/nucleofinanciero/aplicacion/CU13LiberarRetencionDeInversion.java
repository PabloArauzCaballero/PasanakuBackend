package bo.aportaya.nucleofinanciero.aplicacion;

import static bo.aportaya.nucleofinanciero.aplicacion.ReglasDeEjecucion.SERVICIO_INVERSIONES;
import static bo.aportaya.nucleofinanciero.aplicacion.ReglasDeEjecucion.comoOperacion;
import static bo.aportaya.nucleofinanciero.aplicacion.ReglasDeEjecucion.exigirServicio;

import bo.aportaya.nucleofinanciero.dominio.VigenciaDeRetencion.Motivo;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.RetencionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-13 · {@code inversiones} devuelve lo que aparto para una orden que no se hizo.
 *
 * <p>La plata es de la persona pero no esta libre: mientras el aliado contesta, la orden puede confirmarse y se cobra de
 * aca. Quien sabe si la orden murio es {@code inversiones}, y por eso solo lo pide {@code SERVICIO_INVERSIONES}, nunca la
 * persona. Solo LIBERA y solo retenciones de una orden de inversion: ejecutarla es {@code debitarInversion}, con su
 * movimiento.
 */
@Service
public class CU13LiberarRetencionDeInversion {

    private static final String LIBERADA = "LIBERADA";
    private static final String ORDEN_INVERSION = "ORDEN_INVERSION";

    private final Datos datos;
    private final RetencionRepositorio retenciones;
    private final CuentaBilleteraRepositorio cuentas;
    private final CU13RetenerSaldo cu13;

    public CU13LiberarRetencionDeInversion(
            Datos datos, RetencionRepositorio retenciones, CuentaBilleteraRepositorio cuentas, CU13RetenerSaldo cu13) {
        this.datos = datos;
        this.retenciones = retenciones;
        this.cuentas = cuentas;
        this.cu13 = cu13;
    }

    @Transactional
    public CU13RetenerSaldo.SalidaCierre liberar(UUID retencionId, ContextoSesion llamador) {
        exigirServicio(llamador, SERVICIO_INVERSIONES, CodigoError.de(13, 9));
        ContextoSesion ctx = comoOperacion(llamador);
        return datos.conContexto(ctx, dsl -> {
            var retencion = retenciones
                    .ver(dsl, retencionId)
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(13, 3), "Esa retencion no existe."));
            // El motivo y la referencia no cambian nunca despues de retener: mirarlos antes de escribir no abre una
            // carrera.
            // Lo que si cambia es el estado, y ese va en el WHERE del cierre.
            if (!Motivo.INVERSION_VOLUNTARIA.name().equals(retencion.motivo())
                    || retencion
                            .referenciaTipo()
                            .filter(ORDEN_INVERSION::equals)
                            .isEmpty()) {
                throw noEsDeUnaInversion();
            }
            if (LIBERADA.equals(retencion.estado())) {
                // El reintento de un pedido cuya respuesta se perdio: ya esta como se queria, y no se devuelve dos
                // veces.
                var cuenta = cuentas.ver(dsl, retencion.cuentaId()).orElseThrow();
                return new CU13RetenerSaldo.SalidaCierre(retencionId, LIBERADA, cuenta.disponible(), cuenta.retenido());
            }
            return cu13.liberarDentroDe(dsl, retencionId, ctx);
        });
    }

    /** AP-CU13-05, sin decir de que es la retencion. */
    public static ErrorDeNegocio noEsDeUnaInversion() {
        return new ErrorDeNegocio(
                CodigoError.de(13, 5), "Por aca solo se libera lo apartado para una orden de inversion.");
    }
}
