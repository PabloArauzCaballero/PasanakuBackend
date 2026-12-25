package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion.EntradaDespacho;
import bo.aportaya.notificaciones.dominio.Canal;
import bo.aportaya.notificaciones.dominio.VariablesDelAviso;
import bo.aportaya.notificaciones.dominio.puertos.EntregasParaAvisos;
import bo.aportaya.notificaciones.dominio.puertos.GruposParaAvisos;
import bo.aportaya.notificaciones.dominio.puertos.RespuestaFueraDeContrato;
import bo.aportaya.notificaciones.dominio.puertos.SaldoDelMayor;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * H1.S4 / H12 (D-16, decisión TÉCNICA de la orquestadora): los hechos del ciclo cuyo evento NO trae al destinatario se
 * avisan preguntándole al dueño. {@code grupos.grupo_iniciado} → {@code GRUPO_COMPLETO}; {@code grupos.sorteo_revelado}
 * → {@code SORTEO_REALIZADO}; {@code entregas.desembolso_acreditado} → {@code ENTREGA_ACREDITADA};
 * {@code entregas.desembolso_devuelto} → {@code ENTREGA_DEVUELTA}.
 *
 * <p><b>Orden:</b> (1) si el evento ya se consumió, nada (no se molesta al dueño); (2) la consulta al dueño va FUERA
 * de la transacción (una llamada de red adentro deja la transacción esperando a un tercero); (3) en UNA transacción, la
 * marca de consumido ({@code evento_consumido}) y los avisos por CU-80, idempotentes por clave. El mismo evento dos
 * veces deja un solo efecto (98.3.4).
 *
 * <p><b>Degradación declarada (98.2.4):</b> dueño caído ⇒ {@code DuenoNoDisponible} sin marcar consumido (el
 * contenedor reintenta y termina en la cola muerta reprocesable); dueño que contradice al evento o rompe el pacto ⇒
 * {@link RespuestaFueraDeContrato} (cola muerta sin reintento); dueño que dice «no existe» o falta un dato que la
 * plantilla aprobada exige ⇒ se marca consumido y NO sale nada (no se inventa «(sin dato)», como en B-58).
 */
@Service
public class AvisosConsultados {

    public static final String GRUPO_COMPLETO = "GRUPO_COMPLETO";
    public static final String SORTEO_REALIZADO = "SORTEO_REALIZADO";
    public static final String ENTREGA_ACREDITADA = "ENTREGA_ACREDITADA";
    public static final String ENTREGA_DEVUELTA = "ENTREGA_DEVUELTA";
    static final String CONSUMIDOR_GRUPO_INICIADO = "notificaciones.grupo_iniciado";
    static final String CONSUMIDOR_SORTEO = "notificaciones.sorteo_revelado";
    static final String CONSUMIDOR_DESEMBOLSO = "notificaciones.desembolso_acreditado";
    static final String CONSUMIDOR_DEVOLUCION = "notificaciones.desembolso_devuelto";

    private static final Logger BITACORA = LoggerFactory.getLogger(AvisosConsultados.class);
    private static final List<Canal> CANALES = Canal.encendidosPorOmision().stream()
            .sorted(Comparator.comparing(Canal::name))
            .toList();

    private final Datos datos;
    private final Consumidos consumidos;
    private final NotificacionRepositorio notificaciones;
    private final CU80DespacharNotificacion cu80;
    private final GruposParaAvisos grupos;
    private final EntregasParaAvisos entregas;
    private final SaldoDelMayor mayor;
    private final TransactionTemplate transaccion;

    public AvisosConsultados(
            Datos datos,
            NotificacionRepositorio notificaciones,
            CU80DespacharNotificacion cu80,
            GruposParaAvisos grupos,
            EntregasParaAvisos entregas,
            SaldoDelMayor mayor,
            PlatformTransactionManager transacciones,
            @Value("${aportaya.esquema}") String esquema) {
        this.datos = datos;
        this.consumidos = new Consumidos(esquema);
        this.notificaciones = notificaciones;
        this.cu80 = cu80;
        this.grupos = grupos;
        this.entregas = entregas;
        this.mayor = mayor;
        this.transaccion = new TransactionTemplate(transacciones);
    }

    /** {@code grupos.grupo_iniciado}: un aviso por titular de cupo, con la fecha del sorteo que dice grupos. */
    public Resultado alIniciarGrupo(GrupoIniciado hecho, ContextoSesion ctx) {
        if (yaConsumido(hecho.eventoId(), CONSUMIDOR_GRUPO_INICIADO, ctx)) {
            return Resultado.YA_PROCESADO;
        }
        var grupo = grupos.grupo(hecho.grupoId(), correlacion(ctx)).orElse(null);
        if (grupo == null || grupo.fechaSorteo() == null) {
            BITACORA.info(
                    "grupo {}: {}; no se avisa",
                    hecho.grupoId(),
                    grupo == null ? "grupos no lo tiene" : "sin fecha de sorteo");
            return sinAviso(hecho.eventoId(), CONSUMIDOR_GRUPO_INICIADO, ctx);
        }
        if (grupo.cuposTotales() != hecho.cuposTotales()) {
            throw new RespuestaFueraDeContrato("grupos", "cuposTotales distinto del evento grupo_iniciado");
        }
        List<Destino> destinos = new ArrayList<>();
        for (UUID participante : hecho.participantes()) {
            var integrante = grupo.delParticipante(participante)
                    .orElseThrow(() -> new RespuestaFueraDeContrato("grupos", "falta un titular del evento"));
            destinos.add(new Destino(
                    integrante.usuarioId(),
                    GRUPO_COMPLETO + ":" + grupo.grupoId() + ":" + integrante.usuarioId() + ":",
                    VariablesDelAviso.grupoCompleto(grupo.nombre(), grupo.cuposTotales(), grupo.fechaSorteo())));
        }
        return avisar(hecho.eventoId(), CONSUMIDOR_GRUPO_INICIADO, GRUPO_COMPLETO, destinos, ctx);
    }

    /** {@code grupos.sorteo_revelado}: un aviso por titular, con su turno, el total y la fecha de su entrega. */
    public Resultado alRevelarSorteo(SorteoRevelado hecho, ContextoSesion ctx) {
        if (yaConsumido(hecho.eventoId(), CONSUMIDOR_SORTEO, ctx)) {
            return Resultado.YA_PROCESADO;
        }
        var grupo = grupos.grupo(hecho.grupoId(), correlacion(ctx)).orElse(null);
        if (grupo == null) {
            BITACORA.info("sorteo del grupo {}: grupos no lo tiene; no se avisa", hecho.grupoId());
            return sinAviso(hecho.eventoId(), CONSUMIDOR_SORTEO, ctx);
        }
        List<Destino> destinos = new ArrayList<>();
        for (var integrante : grupo.integrantes()) {
            // Los turnos se crean en la MISMA transacción que revela el sorteo: un titular sin turno contradice al
            // evento.
            if (integrante.turno() == null) {
                throw new RespuestaFueraDeContrato("grupos", "sorteo revelado con un titular sin turno");
            }
            destinos.add(new Destino(
                    integrante.usuarioId(),
                    SORTEO_REALIZADO + ":" + grupo.grupoId() + ":" + integrante.usuarioId() + ":",
                    VariablesDelAviso.sorteoRealizado(
                            grupo.nombre(), integrante.turno(), grupo.cuposTotales(), integrante.fechaTurno())));
        }
        return avisar(hecho.eventoId(), CONSUMIDOR_SORTEO, SORTEO_REALIZADO, destinos, ctx);
    }

    /**
     * {@code entregas.desembolso_acreditado}: un aviso al beneficiario. El neto que dice entregas TIENE que ser el monto
     * del evento, en la misma moneda (regla 91: dos fuentes que no coinciden no se avisan); el saldo, del mayor. Un aviso por
     * PAGO y no por entrega: si el banco devolvio el primero, el segundo tambien se avisa.
     */
    public Resultado alAcreditarDesembolso(DesembolsoAcreditado hecho, ContextoSesion ctx) {
        if (yaConsumido(hecho.eventoId(), CONSUMIDOR_DESEMBOLSO, ctx)) {
            return Resultado.YA_PROCESADO;
        }
        UUID correlacion = correlacion(ctx);
        var entrega = entregas.entrega(hecho.entregaId(), correlacion).orElse(null);
        if (entrega == null) {
            BITACORA.info("entrega {}: entregas no la tiene; no se avisa", hecho.entregaId());
            return sinAviso(hecho.eventoId(), CONSUMIDOR_DESEMBOLSO, ctx);
        }
        if (!entrega.moneda().equals(hecho.moneda()) || entrega.neto().compareTo(hecho.monto()) != 0) {
            throw new RespuestaFueraDeContrato("entregas", "el neto no coincide con el monto del desembolso");
        }
        var grupo = grupos.grupo(entrega.grupoId(), correlacion).orElse(null);
        var saldo = mayor.disponible(entrega.usuarioId(), entrega.moneda(), correlacion)
                .orElse(null);
        if (grupo == null || saldo == null) {
            BITACORA.info("entrega {}: {}; no se avisa", hecho.entregaId(), grupo == null ? "sin grupo" : "sin saldo");
            return sinAviso(hecho.eventoId(), CONSUMIDOR_DESEMBOLSO, ctx);
        }
        var destino = new Destino(
                entrega.usuarioId(),
                ENTREGA_ACREDITADA + ":" + entrega.entregaId() + ":" + hecho.pago() + ":",
                VariablesDelAviso.entregaAcreditada(
                        entrega.neto(), entrega.moneda(), grupo.nombre(), entrega.turno(), saldo.monto()));
        return avisar(hecho.eventoId(), CONSUMIDOR_DESEMBOLSO, ENTREGA_ACREDITADA, List.of(destino), ctx);
    }

    /**
     * {@code entregas.desembolso_devuelto}: el banco devolvio la plata. El beneficiario recibe que dato corregir y que su plata
     * sigue reservada. Un aviso por orden devuelta.
     */
    public Resultado alDevolverDesembolso(DesembolsoDevuelto hecho, ContextoSesion ctx) {
        if (yaConsumido(hecho.eventoId(), CONSUMIDOR_DEVOLUCION, ctx)) {
            return Resultado.YA_PROCESADO;
        }
        UUID correlacion = correlacion(ctx);
        var entrega = entregas.entrega(hecho.entregaId(), correlacion).orElse(null);
        if (entrega == null) {
            BITACORA.info("entrega {}: entregas no la tiene; no se avisa la devolucion", hecho.entregaId());
            return sinAviso(hecho.eventoId(), CONSUMIDOR_DEVOLUCION, ctx);
        }
        if (!entrega.moneda().equals(hecho.moneda()) || entrega.neto().compareTo(hecho.monto()) != 0) {
            throw new RespuestaFueraDeContrato("entregas", "el neto no coincide con el monto devuelto");
        }
        var grupo = grupos.grupo(entrega.grupoId(), correlacion).orElse(null);
        if (grupo == null) {
            BITACORA.info("entrega {}: sin grupo; no se avisa la devolucion", hecho.entregaId());
            return sinAviso(hecho.eventoId(), CONSUMIDOR_DEVOLUCION, ctx);
        }
        var destino = new Destino(
                entrega.usuarioId(),
                ENTREGA_DEVUELTA + ":" + hecho.ordenId() + ":",
                VariablesDelAviso.entregaDevuelta(
                        entrega.neto(), entrega.moneda(), grupo.nombre(), entrega.turno(), hecho.motivo()));
        return avisar(hecho.eventoId(), CONSUMIDOR_DEVOLUCION, ENTREGA_DEVUELTA, List.of(destino), ctx);
    }

    private boolean yaConsumido(UUID eventoId, String consumidor, ContextoSesion ctx) {
        return enTransaccion(ctx, dsl -> notificaciones.pagoVisto(dsl, eventoId, consumidor));
    }

    private Resultado sinAviso(UUID eventoId, String consumidor, ContextoSesion ctx) {
        return enTransaccion(
                ctx,
                dsl -> consumidos.registrar(dsl, eventoId, consumidor) ? Resultado.SIN_AVISO : Resultado.YA_PROCESADO);
    }

    private Resultado avisar(
            UUID eventoId, String consumidor, String tipo, List<Destino> destinos, ContextoSesion ctx) {
        return enTransaccion(ctx, dsl -> {
            if (!consumidos.registrar(dsl, eventoId, consumidor)) {
                return Resultado.YA_PROCESADO;
            }
            UUID evento = notificaciones
                    .eventoPorTipo(dsl, tipo)
                    .orElseThrow(() -> new IllegalStateException("El catalogo no tiene el evento " + tipo + " activo"));
            List<String> permitidos = notificaciones
                    .evento(dsl, evento)
                    .map(NotificacionRepositorio.Evento::canalesPermitidos)
                    .orElse(List.of());
            // R12-22: el mismo camino que AvisosDelCiclo. Se prepara un aviso por canal permitido y se confirma el
            // HECHO de cada destinatario: IN_APP (bandeja, D-15) primero y despues SOLO el primer externo viable de la
            // `cadena_respaldo`; los demas quedan en CREADA como respaldo (CU-83 los suprime o los confirma). Un
            // despacho por canal mandaba el mismo hecho por PUSH y por CORREO. Idempotente: preparar dos veces
            // devuelve la misma notificacion y confirmar solo toca las CREADA.
            int registrados = 0;
            for (Destino destino : destinos) {
                for (Canal canal : CANALES) {
                    if (!permitidos.contains(canal.name())) {
                        continue;
                    }
                    cu80.prepararEn(
                            dsl,
                            new EntradaDespacho(
                                    evento,
                                    destino.usuarioId(),
                                    canal.name(),
                                    tipo + "_" + canal.name(),
                                    destino.variables(),
                                    false,
                                    destino.prefijo() + canal.name()),
                            ctx);
                }
                for (var salida : cu80.confirmarEn(dsl, destino.prefijo(), ctx)) {
                    if (salida.envioId() != null) {
                        registrados++;
                    }
                }
            }
            BITACORA.info("{} {}: {} destinatarios, {} envios", tipo, eventoId, destinos.size(), registrados);
            return Resultado.AVISADO;
        });
    }

    /** Una transacción corta con el contexto de RLS; nunca alrededor de una llamada al dueño. */
    private <T> T enTransaccion(ContextoSesion ctx, java.util.function.Function<org.jooq.DSLContext, T> trabajo) {
        return transaccion.execute(estado -> datos.conContexto(ctx, trabajo));
    }

    private static UUID correlacion(ContextoSesion ctx) {
        return UUID.fromString(ctx.traza().id());
    }

    private record Destino(UUID usuarioId, String prefijo, Map<String, String> variables) {}

    public enum Resultado {
        AVISADO,
        SIN_AVISO,
        YA_PROCESADO
    }

    /** {@code grupos.grupo_iniciado}: lo que el aviso necesita del evento (los cupos, para cruzar con grupos). */
    public record GrupoIniciado(UUID eventoId, UUID grupoId, int cuposTotales, List<UUID> participantes) {
        public GrupoIniciado {
            participantes = List.copyOf(participantes);
        }
    }

    public record SorteoRevelado(UUID eventoId, UUID grupoId) {}

    /** {@code pago}: identifica el pago (sale de la referencia del proveedor, que no se guarda ni se muestra). */
    public record DesembolsoAcreditado(UUID eventoId, UUID entregaId, UUID pago, BigDecimal monto, String moneda) {}

    /** {@code motivo}: el codigo de entregas, nunca el texto del banco. */
    public record DesembolsoDevuelto(
            UUID eventoId, UUID entregaId, UUID ordenId, BigDecimal monto, String moneda, String motivo) {}
}
