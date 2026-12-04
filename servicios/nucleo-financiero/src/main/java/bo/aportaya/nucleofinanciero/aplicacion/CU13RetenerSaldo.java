package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.HuellaDePeticion;
import bo.aportaya.nucleofinanciero.dominio.VigenciaDeRetencion;
import bo.aportaya.nucleofinanciero.dominio.VigenciaDeRetencion.Motivo;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.RegistroDeIdempotencia;
import bo.aportaya.nucleofinanciero.infraestructura.RetencionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-13 · Retener y liberar saldo.
 *
 * <p>Retener es apartar plata que sigue siendo de la persona pero que todavia no puede
 * usar. Por eso el caso de uso no toca los saldos: inserta la retencion y el trigger
 * {@code tg_retencion_sincroniza_saldo} recalcula disponible y retenido desde el
 * libro. Escribirlos a mano seria mantener dos verdades sobre la misma plata.
 *
 * <p>La diferencia entre **liberar** y **ejecutar** importa y no es de nombre: liberar
 * devuelve el importe al disponible —la razon de la retencion desaparecio—, ejecutar
 * lo consume porque la operacion que la motivo si ocurrio. Confundirlas duplica o
 * evapora dinero.
 */
@Service
public class CU13RetenerSaldo {

    private static final String OPERACION = "RETENER_SALDO";

    private final Datos datos;
    private final CuentaBilleteraRepositorio cuentas;
    private final RetencionRepositorio retenciones;
    private final Outbox outbox;
    private final Reloj reloj;
    private final RegistroDeIdempotencia idempotencia;

    public CU13RetenerSaldo(
            Datos datos,
            CuentaBilleteraRepositorio cuentas,
            RetencionRepositorio retenciones,
            Outbox outbox,
            Reloj reloj,
            RegistroDeIdempotencia idempotencia) {
        this.datos = datos;
        this.cuentas = cuentas;
        this.retenciones = retenciones;
        this.outbox = outbox;
        this.reloj = reloj;
        this.idempotencia = idempotencia;
    }

    @Transactional
    public SalidaRetencion retener(EntradaRetencion entrada, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            exigirTitular(dsl, entrada.cuentaBilleteraId(), ctx);
            return retenerDentroDe(dsl, entrada, ctx);
        });
    }

    /**
     * La retencion que el cliente puede reintentar: la misma clave con la misma peticion
     * devuelve la misma retencion sin apartar el saldo otra vez; con otra peticion se rechaza.
     */
    @Transactional
    public SalidaRetencion retener(EntradaRetencion entrada, String clave, ContextoSesion ctx) {
        var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            exigirTitular(dsl, entrada.cuentaBilleteraId(), ctx);
            String huella = HuellaDePeticion.de(
                    entrada.cuentaBilleteraId(),
                    entrada.monto(),
                    entrada.motivo(),
                    entrada.transaccionOrigenId(),
                    entrada.referenciaTipo(),
                    entrada.referenciaId(),
                    entrada.expiraEn());
            var previa = idempotencia.buscar(dsl, ctx.usuarioId(), OPERACION, clave, huella);
            if (previa.isPresent()) {
                var guardado = CuerpoDeRetencion.leer(previa.get());
                var cuenta = cuentas.ver(dsl, entrada.cuentaBilleteraId()).orElseThrow();
                return new SalidaRetencion(
                        guardado.retencionId(), cuenta.disponible(), cuenta.retenido(), guardado.expiraEn());
            }
            var salida = retenerDentroDe(dsl, entrada, ctx);
            idempotencia.guardar(
                    dsl,
                    ctx.usuarioId(),
                    OPERACION,
                    clave,
                    huella,
                    201,
                    CuerpoDeRetencion.escribir(salida.retencionId(), salida.expiraEn()),
                    ahora);
            return salida;
        });
    }

    private void exigirTitular(DSLContext dsl, UUID cuentaId, ContextoSesion ctx) {
        var cuenta = cuentas.ver(dsl, cuentaId)
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(13, 1), "Esa billetera no existe."));
        PoliticaDeTitular.exigir(
                ctx, cuenta.usuarioId(), CodigoError.de(13, 1), "Esa billetera no es tuya: no podes apartar su saldo.");
    }

    /** La version para usar dentro de la transaccion de otra operacion. */
    public SalidaRetencion retenerDentroDe(DSLContext dsl, EntradaRetencion entrada, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        Motivo motivo = Motivo.valueOf(entrada.motivo());

        var cuenta = cuentas.bloquear(dsl, entrada.cuentaBilleteraId())
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(13, 1), "Esa billetera no existe."));

        // AP-CU13-01. Se compara contra el DISPONIBLE, no contra el total: lo ya
        // retenido esta comprometido con otra cosa.
        if (entrada.monto().esMayorQue(cuenta.disponible())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(13, 1),
                    "No hay disponible para retener: quedan " + cuenta.disponible() + ".",
                    Map.of(
                            "disponible",
                            cuenta.disponible().toString(),
                            "pedido",
                            entrada.monto().toString()));
        }

        Optional<OffsetDateTime> expira;
        try {
            expira = VigenciaDeRetencion.resolver(
                    motivo, entrada.expiraEn(), retenciones.diasDeVigencia(dsl, cuenta.id()), ahora);
        } catch (IllegalArgumentException fechaMala) {
            throw new ErrorDeNegocio(CodigoError.de(13, 2), fechaMala.getMessage());
        }

        UUID retencionId = retenciones.retener(
                dsl,
                cuenta.id(),
                entrada.monto(),
                motivo.name(),
                entrada.transaccionOrigenId(),
                entrada.referenciaTipo(),
                entrada.referenciaId(),
                expira,
                ahora);

        outbox.emitir(
                dsl,
                new EventoDominio(
                        "nucleo_financiero.saldo_retenido",
                        "retencion_saldo",
                        retencionId,
                        Map.of(
                                "cuentaBilleteraId", cuenta.id().toString(),
                                "monto", entrada.monto().toString(),
                                "motivo", motivo.name()),
                        UUID.fromString(ctx.traza().id())));

        // Se relee la cuenta: el trigger ya corrio y los saldos de `cuenta` son los
        // de antes. Devolver los viejos le mostraria a la app un disponible que ya
        // no existe.
        var despues = cuentas.ver(dsl, cuenta.id()).orElseThrow();
        return new SalidaRetencion(retencionId, despues.disponible(), despues.retenido(), expira.orElse(null));
    }

    /** La razon desaparecio: el importe vuelve al disponible. */
    @Transactional
    public SalidaCierre liberar(UUID retencionId, ContextoSesion ctx) {
        return cerrar(retencionId, "LIBERADA", "nucleo_financiero.retencion_liberada", ctx);
    }

    /** La operacion ocurrio: el importe se consume y no vuelve. */
    @Transactional
    public SalidaCierre ejecutar(UUID retencionId, ContextoSesion ctx) {
        return cerrar(retencionId, "EJECUTADA", "nucleo_financiero.retencion_ejecutada", ctx);
    }

    /**
     * Las variantes para usar DENTRO de la transaccion de otro caso de uso.
     *
     * <p>Existen porque el retiro cierra su retencion en la misma transaccion en que
     * escribe el movimiento: abrir una segunda transaccion romperia el invariante 2 y,
     * peor, dejaria una ventana en la que la retencion ya se cerro pero el movimiento
     * todavia no existe — un instante en que la plata no esta ni retenida ni gastada.
     */
    public SalidaCierre liberarDentroDe(DSLContext dsl, UUID retencionId, ContextoSesion ctx) {
        return cerrarDentroDe(dsl, retencionId, "LIBERADA", "nucleo_financiero.retencion_liberada", ctx);
    }

    public SalidaCierre ejecutarDentroDe(DSLContext dsl, UUID retencionId, ContextoSesion ctx) {
        return cerrarDentroDe(dsl, retencionId, "EJECUTADA", "nucleo_financiero.retencion_ejecutada", ctx);
    }

    private SalidaCierre cerrar(UUID retencionId, String estado, String evento, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var retencion = retenciones
                    .ver(dsl, retencionId)
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(13, 3), "Esa retencion no existe."));
            exigirTitular(dsl, retencion.cuentaId(), ctx);
            return cerrarDentroDe(dsl, retencionId, estado, evento, ctx);
        });
    }

    private SalidaCierre cerrarDentroDe(
            DSLContext dsl, UUID retencionId, String estado, String evento, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        {
            var retencion = retenciones
                    .ver(dsl, retencionId)
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(13, 3), "Esa retencion no existe."));

            // AP-CU13-03. El UPDATE condicional decide, no este `if`: el `if` da el
            // mensaje bueno, la condicion del WHERE evita la carrera.
            if (!VigenciaDeRetencion.estaAbierta(retencion.estado())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(13, 3),
                        "Esa retencion ya esta " + retencion.estado() + ": no admite mas operaciones.",
                        Map.of("estado", retencion.estado()));
            }
            // H4.S2.M3: ReconciliacionDeRetiros (nucleo-financiero) cierra retenciones
            // con un ContextoSesion.deSistema(...) cuyo usuarioId es un identificador
            // de PROCESO, no una fila real de identidad.usuario — escribirlo en
            // liberada_por (FK a identidad.usuario) violaria la restriccion. Mismo
            // patron que CU24RegistrarAsiento.iniciadaPor: sistema, sin autor humano.
            Optional<UUID> liberadaPor = ctx.esSistema() ? Optional.empty() : Optional.of(ctx.usuarioId());
            if (!retenciones.cerrar(dsl, retencionId, estado, liberadaPor, ahora)) {
                throw new ErrorDeNegocio(CodigoError.de(13, 3), "Otra operacion cerro esa retencion primero.");
            }

            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            evento,
                            "retencion_saldo",
                            retencionId,
                            cuerpoDelCierre(
                                    retencionId,
                                    retencion.cuentaId(),
                                    retencion.monto().toString(),
                                    retencion.motivo(),
                                    retencion.referenciaTipo(),
                                    retencion.referenciaId(),
                                    ahora),
                            UUID.fromString(ctx.traza().id())));

            var despues = cuentas.ver(dsl, retencion.cuentaId()).orElseThrow();
            return new SalidaCierre(retencionId, estado, despues.disponible(), despues.retenido());
        }
    }

    /**
     * Trabajo programado: lo que vencio deja de retener plata ajena. Cada liberacion publica
     * {@code nucleo_financiero.retencion_liberada} por outbox en la MISMA transaccion que el UPDATE (REV-C R-C-04b):
     * quien motivo la retencion (la compra a un aliado, CORR-C H5) se entera y cierra lo suyo.
     */
    @Transactional
    public int vencerCaducadas(ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            var liberadas = retenciones.vencerLasCaducadasDevolviendo(dsl, ahora);
            for (var r : liberadas) {
                outbox.emitir(
                        dsl,
                        new EventoDominio(
                                "nucleo_financiero.retencion_liberada",
                                "retencion_saldo",
                                r.id(),
                                cuerpoDelCierre(
                                        r.id(),
                                        r.cuentaId(),
                                        r.monto().toPlainString(),
                                        r.motivo(),
                                        r.referenciaTipo(),
                                        r.referenciaId(),
                                        ahora),
                                UUID.fromString(ctx.traza().id())));
            }
            return liberadas.size();
        });
    }

    /** El cuerpo del cierre: identificadores y el importe, nunca datos de la persona (regla 90.2.1). */
    private static Map<String, Object> cuerpoDelCierre(
            UUID retencionId,
            UUID cuentaId,
            String monto,
            String motivo,
            Optional<String> referenciaTipo,
            Optional<UUID> referenciaId,
            OffsetDateTime cuando) {
        var cuerpo = new java.util.LinkedHashMap<String, Object>();
        cuerpo.put("retencionId", retencionId.toString());
        cuerpo.put("cuentaBilleteraId", cuentaId.toString());
        cuerpo.put("monto", monto);
        cuerpo.put("motivo", motivo);
        referenciaTipo.ifPresent(t -> cuerpo.put("referenciaTipo", t));
        referenciaId.ifPresent(i -> cuerpo.put("referenciaId", i.toString()));
        cuerpo.put("cerradaEn", cuando.toString());
        return cuerpo;
    }

    public record EntradaRetencion(
            UUID cuentaBilleteraId,
            Dinero monto,
            String motivo,
            Optional<UUID> transaccionOrigenId,
            Optional<String> referenciaTipo,
            Optional<UUID> referenciaId,
            Optional<OffsetDateTime> expiraEn) {

        public static EntradaRetencion simple(UUID cuentaId, Dinero monto, String motivo) {
            return new EntradaRetencion(
                    cuentaId, monto, motivo, Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty());
        }
    }

    public record SalidaRetencion(
            UUID retencionId, Dinero saldoDisponible, Dinero saldoRetenido, OffsetDateTime expiraEn) {}

    public record SalidaCierre(UUID retencionId, String estado, Dinero saldoDisponible, Dinero saldoRetenido) {}
}
