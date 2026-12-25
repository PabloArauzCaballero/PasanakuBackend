package bo.aportaya.tarifas.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.tarifas.dominio.CotizacionOficialNoDisponible;
import bo.aportaya.tarifas.dominio.TipoDeCambioOficial;
import bo.aportaya.tarifas.infraestructura.TipoDeCambioRepositorio;
import bo.aportaya.tarifas.infraestructura.TipoDeCambioRepositorio.Guardado;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * La transaccion de guardar una cotizacion oficial ya descargada (D29). Va aparte de {@link CargarTipoDeCambioOficial}
 * a proposito: la descarga es una llamada remota y no puede ocurrir dentro de la transaccion (invariante 6); esta
 * clase solo escribe.
 */
@Service
public class RegistroDeTipoDeCambioOficial {

    /** El proceso que carga la cotizacion: fijo y propio, para poder leerlo en el registro. */
    static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-0000000000d9");

    private final Datos datos;
    private final TipoDeCambioRepositorio tipos;
    private final Reloj reloj;

    public RegistroDeTipoDeCambioOficial(Datos datos, TipoDeCambioRepositorio tipos, Reloj reloj) {
        this.datos = datos;
        this.tipos = tipos;
        this.reloj = reloj;
    }

    @Transactional(timeoutString = "${aportaya.tarifas.tipo-cambio.bcb.timeout-segundos:30}")
    public Guardado registrar(TipoDeCambioOficial cotizacion, String url, Traza traza) {
        var ctx = ContextoSesion.deSistema(PROCESO, traza);
        var guardado = datos.conContexto(
                ctx, dsl -> tipos.registrar(dsl, cotizacion, url, reloj.ahora().atOffset(ZoneOffset.UTC)));
        if (guardado == Guardado.DIVERGE) {
            // La transaccion no escribio nada: se rechaza para que la tarea alerte. No se pisa la cotizacion existente.
            throw new CotizacionOficialNoDisponible(
                    "ya hay otra cotizacion distinta para esa fecha y ese par: no se pisa");
        }
        return guardado;
    }
}
