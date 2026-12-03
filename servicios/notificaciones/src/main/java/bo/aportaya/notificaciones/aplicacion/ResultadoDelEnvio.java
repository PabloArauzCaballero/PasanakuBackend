package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.AdaptadorMensajeria;
import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.Detalle;
import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.RespaldoAlResolver;
import bo.aportaya.notificaciones.dominio.EsperaDeReintento;
import bo.aportaya.notificaciones.infraestructura.EnvioRepositorio;
import bo.aportaya.notificaciones.infraestructura.EnvioRepositorio.EnCola;
import bo.aportaya.notificaciones.infraestructura.ProveedorRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * CU-83 paso 3: lo que se escribe con el acuse de UN envio, en la transaccion de ese envio (R9-02): enviado, reprogramado
 * o a la cola muerta, con su evento de outbox y la resolucion del respaldo de canales (R12-15). Separado de
 * {@link CU83DespacharLote} sin cambiar comportamiento (tope de 300 lineas del barrido).
 */
final class ResultadoDelEnvio {

    private final EnvioRepositorio envios;
    private final ProveedorRepositorio proveedores;
    private final Outbox outbox;
    private final Duration techoDeEspera;
    private final RespaldoAlResolver respaldo;

    ResultadoDelEnvio(
            EnvioRepositorio envios,
            ProveedorRepositorio proveedores,
            Outbox outbox,
            Duration techoDeEspera,
            RespaldoAlResolver respaldo) {
        this.envios = envios;
        this.proveedores = proveedores;
        this.outbox = outbox;
        this.techoDeEspera = techoDeEspera;
        this.respaldo = respaldo;
    }

    Detalle marcar(
            DSLContext dsl,
            EnCola item,
            String proveedor,
            AdaptadorMensajeria.Resultado resultado,
            short intento,
            OffsetDateTime ahora,
            ContextoSesion ctx) {
        proveedores.registrarResultado(dsl, proveedor, resultado.aceptado());

        if (resultado.aceptado()) {
            envios.marcarEnviado(dsl, item.envioId(), resultado.idMensajeProveedor(), ahora);
            envios.sacarDeLaCola(dsl, item.colaId());
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "notificaciones.notificacion_enviada",
                            "envio_notificacion",
                            item.envioId(),
                            Map.of("proveedor", proveedor, "canal", item.canal().name()),
                            UUID.fromString(ctx.traza().id())));
            respaldo.entregado(dsl, item, ctx);
            return new Detalle(item.envioId(), proveedor, "ENVIADO", intento);
        }

        if (intento >= item.maxIntentos()) {
            // AP-CU83-05. Cola muerta, con aviso: un mensaje que nadie va a
            // mirar es lo mismo que un mensaje perdido.
            return aColaMuerta(dsl, item, proveedor, "AGOTADOS_LOS_REINTENTOS", intento, ahora, ctx);
        }
        OffsetDateTime proximo =
                ahora.plus(EsperaDeReintento.para(item.envioId().toString(), intento, techoDeEspera));
        envios.reprogramar(dsl, item.colaId(), item.envioId(), proximo, resultado.codigoError());
        return new Detalle(item.envioId(), proveedor, "EN_COLA", intento);
    }

    Detalle aColaMuerta(
            DSLContext dsl,
            EnCola item,
            String proveedor,
            String motivo,
            short intentos,
            OffsetDateTime ahora,
            ContextoSesion ctx) {
        envios.aColaMuerta(dsl, item.colaId(), item.envioId(), motivo, "{}", ahora);
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "notificaciones.notificacion_fallida",
                        "envio_notificacion",
                        item.envioId(),
                        Map.of("motivo", motivo),
                        UUID.fromString(ctx.traza().id())));
        respaldo.fallido(dsl, item, ctx);
        return new Detalle(item.envioId(), proveedor, "COLA_MUERTA", intentos);
    }
}
