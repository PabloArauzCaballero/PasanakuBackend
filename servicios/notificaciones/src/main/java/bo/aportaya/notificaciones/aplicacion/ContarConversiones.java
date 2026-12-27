package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.aplicacion.AvisosDelCiclo.AporteAplicado;
import bo.aportaya.notificaciones.aplicacion.AvisosDelCiclo.AvisoTodaviaSinPreparar;
import bo.aportaya.notificaciones.infraestructura.CampanaPushRepositorio;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-182 · la conversion se cuenta con el pago ya aplicado en el mayor. Va aparte de {@link AvisosDelCiclo}, con su
 * propio consumidor y su propia transaccion: si medir falla, la confirmacion del pago le llega igual a la persona.
 */
@Service
public class ContarConversiones {

    /** Marca por pago (id = pagoId): el hecho puede re-emitirse con otro id y el pago cuenta una sola vez. */
    static final String MARCA = "notificaciones.conversion_de_campana";

    private final Datos datos;
    private final Consumidos consumidos;
    private final NotificacionRepositorio notificaciones;
    private final CampanaPushRepositorio hechos;
    private final CU182MedirCampanaPush campanas;

    public ContarConversiones(
            Datos datos,
            NotificacionRepositorio notificaciones,
            CampanaPushRepositorio hechos,
            CU182MedirCampanaPush campanas,
            @Value("${aportaya.esquema}") String esquema) {
        this.datos = datos;
        this.consumidos = new Consumidos(esquema);
        this.notificaciones = notificaciones;
        this.hechos = hechos;
        this.campanas = campanas;
    }

    /** Cuantas conversiones sumo. Sin aviso preparado no se sabe quien pago: no se cuenta, y no se inventa. */
    @Transactional
    public int alAplicarAporte(AporteAplicado aplicado, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            // El cobro, que dice quien pago, llega por otro topico: si todavia no llego, se reintenta.
            if (!notificaciones.pagoVisto(dsl, aplicado.pagoId(), AvisosDelCiclo.MARCA_PAGO_VISTO)) {
                throw new AvisoTodaviaSinPreparar(aplicado.pagoId());
            }
            if (!consumidos.registrar(dsl, aplicado.pagoId(), MARCA)) {
                return 0;
            }
            return hechos.usuarioDelHecho(dsl, AvisosDelCiclo.claveDelHecho(aplicado.pagoId()))
                    .map(usuario -> campanas.convertirAhora(dsl, usuario, "PAGAR_APORTE"))
                    .orElse(0);
        });
    }
}
