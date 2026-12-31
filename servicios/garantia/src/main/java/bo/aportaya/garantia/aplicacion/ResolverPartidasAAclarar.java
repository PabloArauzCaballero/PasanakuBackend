package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.dominio.AsientoDePartidaDevuelta;
import bo.aportaya.garantia.dominio.puertos.TitularDelParticipante;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.garantia.infraestructura.PasosDePartidaRepositorio;
import bo.aportaya.garantia.infraestructura.PasosDePartidaRepositorio.Partida;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Modelo A · una partida a aclarar vuelve a quien la pago, con dos personas y motivo: una propone y otra autoriza. No hay
 * otra salida: el destino y el importe salen de la partida, no de quien firma. {@code nucleo-financiero} mueve la
 * billetera y asienta al recibir {@code garantia.partida_devuelta}. Nace apagado con el modelo.
 */
@Service
@ConditionalOnProperty(name = "aportaya.modelo-a.habilitado", havingValue = "true")
public class ResolverPartidasAAclarar {

    public static final String EVENTO = "garantia.partida_devuelta";
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-0000000000fa");

    public enum Resultado {
        HECHO,
        YA_ESTABA
    }

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final PasosDePartidaRepositorio pasos;
    private final FondoRepositorio fondos;
    private final TitularDelParticipante titulares;
    private final Outbox outbox;
    private final Reloj reloj;

    public ResolverPartidasAAclarar(
            Datos datos,
            PlatformTransactionManager transacciones,
            PasosDePartidaRepositorio pasos,
            FondoRepositorio fondos,
            TitularDelParticipante titulares,
            Outbox outbox,
            Reloj reloj) {
        this.datos = datos;
        this.transaccion = new TransactionTemplate(transacciones);
        this.pasos = pasos;
        this.fondos = fondos;
        this.titulares = titulares;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    /** Lo que se muestra: sin identificadores de la persona. */
    public record Pendiente(
            UUID id,
            UUID grupoId,
            String monto,
            String moneda,
            String origen,
            boolean propuesta,
            boolean propuestaPorMi,
            boolean conPagador) {}

    public List<Pendiente> pendientes(ContextoSesion quien) {
        return enSistema(quien, pasos::abiertas).stream()
                .map(p -> new Pendiente(
                        p.id(),
                        p.grupoId(),
                        p.monto().toPlainString(),
                        p.moneda(),
                        p.origen(),
                        p.propuestaPor() != null,
                        quien.usuarioId().equals(p.propuestaPor()),
                        p.participanteId() != null))
                .toList();
    }

    public Resultado proponer(UUID partidaId, String motivo, ContextoSesion quien) {
        exigirMotivo(motivo);
        return enSistema(quien, dsl -> {
            bloquearFondoDe(dsl, partidaId);
            var propuesta = pasos.actor(dsl, partidaId, "PROPUESTA");
            if (propuesta.isPresent()) {
                if (propuesta.get().equals(quien.usuarioId())) {
                    return Resultado.YA_ESTABA;
                }
                throw noSePuede("Esa partida ya tiene una propuesta.");
            }
            var partida = abierta(dsl, partidaId);
            if (partida.participanteId() == null) {
                throw noSePuede("No consta quien pago esa partida: no se puede devolver desde aca.");
            }
            pasos.firmar(dsl, partidaId, "PROPUESTA", quien.usuarioId(), motivo, ahora());
            return Resultado.HECHO;
        });
    }

    public Resultado autorizar(UUID partidaId, String motivo, ContextoSesion quien) {
        exigirMotivo(motivo);
        // La llamada a grupos va FUERA de la transaccion que bloquea el fondo.
        var previa = enSistema(quien, dsl -> {
            var autorizada = pasos.actor(dsl, partidaId, "AUTORIZADA");
            if (autorizada.isPresent()) {
                return null;
            }
            return abierta(dsl, partidaId);
        });
        UUID usuario = previa == null || previa.participanteId() == null
                ? null
                : titulares
                        .usuarioDe(previa.participanteId())
                        .orElseThrow(
                                () -> noSePuede("No se pudo confirmar a quien le vuelve: no se devuelve todavia."));
        return enSistema(quien, dsl -> {
            var fondoId = bloquearFondoDe(dsl, partidaId);
            var autorizada = pasos.actor(dsl, partidaId, "AUTORIZADA");
            if (autorizada.isPresent()) {
                if (autorizada.get().equals(quien.usuarioId())) {
                    return Resultado.YA_ESTABA;
                }
                throw noSePuede("Esa partida ya se autorizo.");
            }
            var partida = abierta(dsl, partidaId);
            var propuso = pasos.actor(dsl, partidaId, "PROPUESTA")
                    .orElseThrow(() -> noSePuede("Todavia nadie propuso esa devolucion."));
            if (propuso.equals(quien.usuarioId())) {
                throw noSePuede("Quien la propuso no la autoriza.");
            }
            if (usuario == null || usuario.equals(quien.usuarioId()) || usuario.equals(propuso)) {
                throw noSePuede("Nadie propone ni autoriza una devolucion a su favor.");
            }
            pasos.firmar(dsl, partidaId, "AUTORIZADA", quien.usuarioId(), motivo, ahora());
            devolver(dsl, fondoId, partida, usuario, quien);
            return Resultado.HECHO;
        });
    }

    private void devolver(DSLContext dsl, UUID fondoId, Partida partida, UUID usuario, ContextoSesion quien) {
        var fondo = fondos.bloquear(dsl, fondoId).orElseThrow();
        var moneda = Moneda.valueOf(partida.moneda());
        Dinero monto = Dinero.de(partida.monto(), moneda);
        boolean enElFondo = !"SOBRANTE".equals(partida.origen());
        String cuenta =
                switch (partida.origen()) {
                    case "APORTE" -> "FONDO_DEL_GRUPO";
                    case "REPOSICION" -> "CUENTA_POR_COBRAR_AL_MOROSO";
                    default -> "POZO_DEL_GRUPO";
                };
        fondos.registrarMovimiento(
                        dsl,
                        fondoId,
                        "AJUSTE_CONTABLE",
                        monto,
                        fondo.saldoDisponible(),
                        enElFondo ? "RESUELTA_EN_FONDO" : "RESUELTA_EN_POZO",
                        partida.referenciaId(),
                        "Partida devuelta a quien la pago",
                        quien.usuarioId(),
                        "RESOLVER|" + partida.referenciaId(),
                        ahora())
                .orElseThrow(() -> new IllegalStateException("La partida ya tenia su movimiento de cierre."));
        outbox.emitir(
                dsl,
                new EventoDominio(
                        EVENTO,
                        "movimiento_fondo",
                        partida.id(),
                        Map.of(
                                "grupoId", partida.grupoId().toString(),
                                "partidaId", partida.id().toString(),
                                "usuarioId", usuario.toString(),
                                "bolsillo", enElFondo ? "FONDO" : "POZO",
                                "monto", monto.toString(),
                                "moneda", moneda.name(),
                                "asiento", new AsientoDePartidaDevuelta(partida.id(), cuenta, monto).comoCarga()),
                        UUID.fromString(quien.traza().id())));
    }

    private <T> T enSistema(ContextoSesion quien, java.util.function.Function<DSLContext, T> trabajo) {
        var sistema = ContextoSesion.deSistema(PROCESO, quien.traza());
        return transaccion.execute(t -> datos.conContexto(sistema, trabajo::apply));
    }

    private UUID bloquearFondoDe(DSLContext dsl, UUID partidaId) {
        var fondoId = pasos.fondoDe(dsl, partidaId).orElseThrow(() -> noSePuede("Esa partida no existe."));
        fondos.bloquear(dsl, fondoId).orElseThrow();
        return fondoId;
    }

    private Partida abierta(DSLContext dsl, UUID partidaId) {
        return pasos.abierta(dsl, partidaId).orElseThrow(() -> noSePuede("Esa partida no esta pendiente."));
    }

    private static void exigirMotivo(String motivo) {
        if (motivo == null || motivo.isBlank() || motivo.length() > 200) {
            throw noSePuede("Falta el motivo, de hasta 200 caracteres.");
        }
    }

    private static ErrorDeNegocio noSePuede(String mensaje) {
        return new ErrorDeNegocio(CodigoError.de(29, 8), mensaje);
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
