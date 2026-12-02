package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.dominio.Canal;
import bo.aportaya.notificaciones.dominio.EleccionDeProveedor;
import bo.aportaya.notificaciones.dominio.EsperaDeReintento;
import bo.aportaya.notificaciones.infraestructura.EnvioRepositorio;
import bo.aportaya.notificaciones.infraestructura.EnvioRepositorio.EnCola;
import bo.aportaya.notificaciones.infraestructura.ProveedorRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-83 · Enrutar el envio por proveedor de mensajeria.
 *
 * <p><b>Tomar, enviar, marcar</b> (ADR-018, regla 96.3.4), cada paso en su transaccion:
 * <ol>
 *   <li><b>Tomar y reservar</b>, en una transaccion corta: {@code FOR UPDATE SKIP LOCKED} y, en la misma, {@code
 *       intentos + 1} y {@code bloqueada_hasta}. Se confirma ANTES de enviar: dos replicas no toman el mismo envio, y
 *       el intento queda contado aunque todo lo que sigue falle.
 *   <li><b>Enviar</b>, FUERA de toda transaccion de la base, con la {@code clave_idempotencia} del envio (R-NOT-01,
 *       paso 4 de CU-83): si el mismo envio vuelve a salir, el proveedor lo reconoce.
 *   <li><b>Marcar</b> el resultado de CADA envio en su propia transaccion. Si marcar falla, se deshace solo ese envio
 *       y se lo devuelve a la cola sin tocar {@code envio_notificacion}; los demas del lote quedan confirmados.
 * </ol>
 *
 * <p>Antes todo el lote era UNA transaccion con el envio adentro: un solo envio que fallara al marcarse deshacia el
 * lote entero —tambien el contador de intentos y la cola muerta— y cada lote volvia a mandar los mensajes ya
 * aceptados, sin fin (B-24 / R9-02). Ahora el envio que no se puede marcar agota sus intentos y termina en cola
 * muerta, que es un lugar donde alguien mira, no un agujero.
 *
 * <p>Si quien lo llama ya abrio una transaccion (las pruebas que miran el lote entero), los pasos se suman a esa:
 * {@code PROPAGATION_REQUIRED}. El trabajo programado ({@code trabajos.DespachoDeLaCola}) lo llama sin ninguna.
 */
@Service
public class CU83DespacharLote {

    private static final Logger LOG = LoggerFactory.getLogger(CU83DespacharLote.class);

    private final Datos datos;
    private final EnvioRepositorio envios;
    private final ProveedorRepositorio proveedores;
    private final Outbox outbox;
    private final Reloj reloj;
    private final int umbralDeSalud;
    private final java.time.Duration techoDeEspera;
    private final java.time.Duration reserva;
    private final AdaptadorMensajeria adaptador;
    private final TransactionTemplate transaccion;
    private final RespaldoAlResolver respaldo;

    public CU83DespacharLote(
            Datos datos,
            EnvioRepositorio envios,
            ProveedorRepositorio proveedores,
            Outbox outbox,
            Reloj reloj,
            @Value("${aportaya.proveedores.umbral-de-salud}") int umbralDeSalud,
            @Value("${aportaya.envios.techo-de-espera}") java.time.Duration techoDeEspera,
            @Value("${aportaya.envios.reserva}") java.time.Duration reserva,
            AdaptadorMensajeria adaptador,
            PlatformTransactionManager gestor,
            RespaldoAlResolver respaldo) {
        this.datos = datos;
        this.envios = envios;
        this.proveedores = proveedores;
        this.outbox = outbox;
        this.reloj = reloj;
        this.umbralDeSalud = umbralDeSalud;
        this.techoDeEspera = techoDeEspera;
        this.reserva = reserva;
        this.adaptador = adaptador;
        this.transaccion = new TransactionTemplate(gestor);
        this.respaldo = respaldo;
    }

    /**
     * R12-15: el respaldo de un aviso se decide al ENTREGAR. Cuando el envio externo elegido de un hecho se resuelve,
     * en la MISMA transaccion que lo marca: si salio, los respaldos que esperaban sobran; si fue a la cola muerta, se
     * confirma el siguiente de {@code cadena_respaldo}. Lo implementa {@code RespaldoDeCanales}.
     */
    public interface RespaldoAlResolver {
        void entregado(DSLContext dsl, EnCola envio, ContextoSesion ctx);

        void fallido(DSLContext dsl, EnCola envio, ContextoSesion ctx);

        /** Sin respaldos (pruebas de CU-83 que no los ejercitan). */
        RespaldoAlResolver NINGUNO = new RespaldoAlResolver() {
            @Override
            public void entregado(DSLContext dsl, EnCola envio, ContextoSesion ctx) {}

            @Override
            public void fallido(DSLContext dsl, EnCola envio, ContextoSesion ctx) {}
        };
    }

    /**
     * El puerto hacia afuera.
     *
     * <p>Una interfaz y no una clase concreta porque el default del proyecto es el
     * **simulador**: nada sale de verdad hasta que alguien conecte un adaptador real,
     * y eso es una decision de despliegue, no de este codigo.
     *
     * <p>{@code claveIdempotencia} es la del envio, no la del proveedor: el adaptador real la pasa al proveedor para
     * que el mismo envio, mandado dos veces (reintento, conmutacion, marca fallida), salga una sola.
     */
    public interface AdaptadorMensajeria {
        Resultado enviar(
                String proveedorCodigo, Canal canal, String destinatario, UUID envioId, String claveIdempotencia);

        record Resultado(boolean aceptado, String idMensajeProveedor, String codigoError) {}
    }

    public SalidaLote ejecutar(EntradaLote entrada, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);

        // 1) Tomar y reservar: transaccion corta, confirmada antes de mandar nada.
        Tomado tomado = enTransaccion(ctx, dsl -> {
            List<EnCola> lote = envios.tomar(dsl, entrada.particion(), ahora, entrada.cuantos());
            envios.reservar(dsl, lote.stream().map(EnCola::colaId).toList(), ahora.plus(reserva));
            return new Tomado(lote, proveedores.activos(dsl));
        });

        List<Detalle> detalles = new ArrayList<>();
        for (EnCola item : tomado.lote()) {
            detalles.add(despacharUno(item, tomado.candidatos(), ctx, ahora));
        }
        return new SalidaLote(tomado.lote().size(), detalles);
    }

    private Detalle despacharUno(
            EnCola item, List<EleccionDeProveedor.Candidato> candidatos, ContextoSesion ctx, OffsetDateTime ahora) {
        // Este es el intento numero `intento`: la reserva ya lo conto.
        short intento = (short) (item.intentos() + 1);

        if (item.intentos() >= item.maxIntentos()) {
            // Ya se gastaron todos sin que ninguno quedara registrado (marcas fallidas, caidas del proceso): no se
            // manda otra vez, se deja donde alguien mira.
            return enTransaccion(
                    ctx, dsl -> aColaMuerta(dsl, item, null, "AGOTADOS_LOS_REINTENTOS", item.intentos(), ahora, ctx));
        }

        // Quien ya fallo para este envio no se vuelve a intentar en la misma
        // ronda: seria gastar el reintento en el proveedor que acaba de caerse.
        Optional<EleccionDeProveedor.Candidato> elegido =
                EleccionDeProveedor.elegir(candidatos, item.canal(), new ArrayList<>(), umbralDeSalud);
        if (elegido.isEmpty()) {
            // AP-CU83-01: ningun proveedor sirve para ese canal. No se reintenta a ciegas; se saca de la cola y queda
            // registrado.
            return enTransaccion(ctx, dsl -> {
                envios.aColaMuerta(dsl, item.colaId(), item.envioId(), "SIN_PROVEEDOR_PARA_CANAL", "{}", ahora);
                respaldo.fallido(dsl, item, ctx);
                return new Detalle(item.envioId(), null, "COLA_MUERTA", item.intentos());
            });
        }
        String proveedor = elegido.get().codigo();

        // 2) Enviar, fuera de la base.
        AdaptadorMensajeria.Resultado resultado;
        try {
            resultado = adaptador.enviar(
                    proveedor, item.canal(), item.destinatario(), item.envioId(), item.claveIdempotencia());
        } catch (RuntimeException caido) {
            // El adaptador que revienta es un proveedor que no acepto: mismo camino que un rechazo.
            resultado = new AdaptadorMensajeria.Resultado(false, null, "ERROR_DEL_ADAPTADOR");
        }
        AdaptadorMensajeria.Resultado acuse = resultado;

        // 3) Marcar, en la transaccion de ESTE envio.
        try {
            return enTransaccion(ctx, dsl -> marcar(dsl, item, proveedor, acuse, intento, ahora, ctx));
        } catch (RuntimeException alMarcar) {
            // Solo se deshizo este envio. Vuelve a la cola sin tocar envio_notificacion (que puede ser justo lo que
            // no se deja escribir); el intento ya esta contado, asi que no vuelve para siempre.
            LOG.warn(
                    "CU-83: no se pudo registrar el resultado del envio {} (intento {}); vuelve a la cola",
                    item.envioId(),
                    intento,
                    alMarcar);
            OffsetDateTime proximo =
                    ahora.plus(EsperaDeReintento.para(item.envioId().toString(), intento, techoDeEspera));
            try {
                enTransaccion(ctx, dsl -> {
                    envios.liberar(dsl, item.colaId(), proximo);
                    return null;
                });
            } catch (RuntimeException tampoco) {
                // Ni eso: la reserva vence sola en `bloqueada_hasta`.
                LOG.warn("CU-83: tampoco se pudo liberar el envio {}; la reserva vence sola", item.envioId(), tampoco);
            }
            return new Detalle(item.envioId(), proveedor, "ERROR_AL_REGISTRAR", intento);
        }
    }

    private Detalle marcar(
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

    private Detalle aColaMuerta(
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

    /** Un paso, en su transaccion (o en la de quien llama, si ya hay una), con el contexto de la sesion. */
    private <T> T enTransaccion(ContextoSesion ctx, Function<DSLContext, T> paso) {
        return transaccion.execute(estado -> datos.conContexto(ctx, paso::apply));
    }

    private record Tomado(List<EnCola> lote, List<EleccionDeProveedor.Candidato> candidatos) {}

    public record EntradaLote(String particion, int cuantos) {}

    public record SalidaLote(int tomados, List<Detalle> detalle) {}

    public record Detalle(UUID envioId, String proveedorCodigo, String estado, short intentos) {}
}
