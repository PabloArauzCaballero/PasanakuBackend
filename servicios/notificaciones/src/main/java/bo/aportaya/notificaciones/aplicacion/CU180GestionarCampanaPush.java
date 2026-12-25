package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.dominio.Canal;
import bo.aportaya.notificaciones.dominio.campanas.PoliticaDeMarketing;
import bo.aportaya.notificaciones.dominio.puertos.ProveedorDePush;
import bo.aportaya.notificaciones.infraestructura.CampanaPushRepositorio;
import bo.aportaya.notificaciones.infraestructura.CampanaPushRepositorio.Campana;
import bo.aportaya.notificaciones.infraestructura.CampanaPushRepositorio.Contenido;
import bo.aportaya.notificaciones.infraestructura.DestinatarioDeCampanaRepositorio;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-180 · armar una campana push, probarla en el propio telefono, pedir aprobacion y decidirla.
 *
 * <p>Cuatro ojos: quien la creo no la aprueba, y se aprueba la EDICION que se leyo; las dos cosas van en el {@code UPDATE}.
 * Editar la devuelve a borrador. Cada decision deja su evento en el outbox, en la misma transaccion.
 */
@Service
public class CU180GestionarCampanaPush {

    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000a1b");

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final CampanaPushRepositorio campanas;
    private final DestinatarioDeCampanaRepositorio destinatarios;
    private final NotificacionRepositorio canales;
    private final ProveedorDePush proveedor;
    private final Outbox outbox;
    private final Reloj reloj;

    public CU180GestionarCampanaPush(
            Datos datos,
            PlatformTransactionManager transacciones,
            CampanaPushRepositorio campanas,
            DestinatarioDeCampanaRepositorio destinatarios,
            NotificacionRepositorio canales,
            ProveedorDePush proveedor,
            Outbox outbox,
            Reloj reloj) {
        this.datos = datos;
        this.transaccion = new TransactionTemplate(transacciones);
        this.campanas = campanas;
        this.destinatarios = destinatarios;
        this.canales = canales;
        this.proveedor = proveedor;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    public Campana crear(Contenido c, UUID clave, ContextoSesion ctx) {
        validar(c);
        return en(ctx, dsl -> {
            campanas.crear(dsl, c, ctx.usuarioId(), clave, ahora());
            Campana guardada = campanas.porClave(dsl, clave).orElseThrow(CampanaNoEncontrada::new);
            if (!guardada.creadaPor().equals(ctx.usuarioId())) {
                throw new ConflictoDeEstado(CodigoError.de(180, 6), "Esa clave ya se uso para otra campana.");
            }
            return guardada;
        });
    }

    public Campana ver(UUID id, ContextoSesion ctx) {
        return en(ctx, dsl -> campanas.porId(dsl, id).orElseThrow(CampanaNoEncontrada::new));
    }

    public List<Campana> listar(int limite, OffsetDateTime antesDe, UUID antesDeId, ContextoSesion ctx) {
        return en(ctx, dsl -> campanas.pagina(dsl, limite, antesDe, antesDeId));
    }

    public Campana editar(UUID id, int edicion, Contenido c, ContextoSesion ctx) {
        validar(c);
        return en(ctx, dsl -> {
            campanas.porId(dsl, id).orElseThrow(CampanaNoEncontrada::new);
            if (!campanas.editar(dsl, id, edicion, c)) {
                throw cambio();
            }
            return campanas.porId(dsl, id).orElseThrow(CampanaNoEncontrada::new);
        });
    }

    public Campana pedirAprobacion(UUID id, ContextoSesion ctx) {
        return mover(id, "EN_REVISION", ctx, "BORRADOR");
    }

    public Campana aprobar(UUID id, int edicion, ContextoSesion ctx) {
        return revisar(id, edicion, "APROBADA", null, ctx);
    }

    public Campana rechazar(UUID id, int edicion, String motivo, ContextoSesion ctx) {
        if (motivo == null || motivo.isBlank()) {
            throw new ErrorDeNegocio(CodigoError.de(180, 5), "Conta por que la rechazas.");
        }
        return revisar(id, edicion, "RECHAZADA", motivo.strip(), ctx);
    }

    public Campana pausar(UUID id, ContextoSesion ctx) {
        return mover(id, "PAUSADA", ctx, "ENVIANDO");
    }

    public Campana reanudar(UUID id, ContextoSesion ctx) {
        return mover(id, "ENVIANDO", ctx, "PAUSADA");
    }

    public Campana cancelar(UUID id, ContextoSesion ctx) {
        return mover(id, "CANCELADA", ctx, "BORRADOR", "EN_REVISION", "APROBADA", "ENVIANDO", "PAUSADA", "RECHAZADA");
    }

    /**
     * La prueba sale al telefono de quien la pide, con el texto guardado. No cuenta para los resultados ni para el tope:
     * no toca {@code destinatario_campana}. El proveedor se llama fuera de la transaccion (ADR-018).
     */
    public ResultadoDePrueba probar(UUID id, ContextoSesion ctx) {
        Campana c = ver(id, ctx);
        String telefono = en(sistema(ctx), dsl -> canales.canalVerificado(dsl, ctx.usuarioId(), Canal.PUSH))
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(180, 4),
                        "Para probarla, entra a la app con tu cuenta en tu telefono y permiti los avisos."))
                .identificador();
        UUID prueba = UUID.randomUUID();
        var entrega = proveedor.entregar(
                telefono,
                "prueba:" + prueba,
                new ProveedorDePush.AvisoPush(
                        c.texto().titulo(),
                        c.texto().cuerpo(),
                        Map.of("ruta", c.texto().ruta())));
        return entrega.estado() == ProveedorDePush.Estado.ENTREGADO
                ? ResultadoDePrueba.ACEPTADA
                : ResultadoDePrueba.NO_SALIO;
    }

    public enum ResultadoDePrueba {
        ACEPTADA,
        NO_SALIO
    }

    public int alcance(String publico, ContextoSesion ctx) {
        return en(sistema(ctx), dsl -> destinatarios.alcance(dsl, publico));
    }

    public PoliticaDeMarketing politica(ContextoSesion ctx) {
        return en(ctx, dsl -> campanas.politica(dsl, ahora()));
    }

    /** Al cambiarla una persona deja de ser provisoria: alguien del negocio la decidio. */
    public PoliticaDeMarketing definirPolitica(PoliticaDeMarketing p, ContextoSesion ctx) {
        return en(ctx, dsl -> {
            var decidida = new PoliticaDeMarketing(
                    p.descansoDesde(), p.descansoHasta(), p.maximoEnvios(), p.ventanaDias(), false);
            campanas.definirPolitica(dsl, decidida, ctx.usuarioId(), ahora());
            return decidida;
        });
    }

    private Campana revisar(UUID id, int edicion, String hasta, String motivo, ContextoSesion ctx) {
        return en(ctx, dsl -> {
            if (!campanas.revisar(dsl, id, edicion, ctx.usuarioId(), hasta, motivo, ahora())) {
                // El UPDATE ya decidio; la lectura es solo para contestar por que.
                Campana c = campanas.porId(dsl, id).orElseThrow(CampanaNoEncontrada::new);
                if (c.creadaPor().equals(ctx.usuarioId())) {
                    throw new ConflictoDeEstado(
                            CodigoError.de(180, 3), "La tiene que revisar otra persona: vos la creaste.");
                }
                throw cambio();
            }
            return anotar(dsl, id, ctx);
        });
    }

    private Campana mover(UUID id, String hasta, ContextoSesion ctx, String... desde) {
        return en(ctx, dsl -> {
            campanas.porId(dsl, id).orElseThrow(CampanaNoEncontrada::new);
            if (!campanas.pasar(dsl, id, hasta, desde)) {
                throw cambio();
            }
            return anotar(dsl, id, ctx);
        });
    }

    private Campana anotar(DSLContext dsl, UUID id, ContextoSesion ctx) {
        Campana c = campanas.porId(dsl, id).orElseThrow(CampanaNoEncontrada::new);
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "notificaciones.campana_push_actualizada",
                        "campana_push",
                        id,
                        Map.of(
                                "estado", c.estado(),
                                "edicion", c.edicion(),
                                "actorId", ctx.usuarioId().toString()),
                        UUID.fromString(ctx.traza().id())));
        return c;
    }

    private void validar(Contenido c) {
        if (c.nombre() == null || c.nombre().isBlank() || c.nombre().length() > 80) {
            throw new ErrorDeNegocio(CodigoError.de(180, 2), "Ponele un nombre de hasta 80 caracteres.");
        }
        c.texto().problema().ifPresent(p -> {
            throw new ErrorDeNegocio(CodigoError.de(180, 2), p);
        });
        if (c.programadaPara() != null && c.programadaPara().isBefore(ahora())) {
            throw new ErrorDeNegocio(CodigoError.de(180, 2), "La fecha de envio ya paso.");
        }
    }

    private static ConflictoDeEstado cambio() {
        return new ConflictoDeEstado(
                CodigoError.de(180, 6), "La campana cambio mientras la mirabas. Volve a abrirla y proba de nuevo.");
    }

    private static ContextoSesion sistema(ContextoSesion ctx) {
        return ContextoSesion.deSistema(PROCESO, ctx.traza());
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().truncatedTo(ChronoUnit.MICROS).atOffset(ZoneOffset.UTC);
    }

    private <R> R en(ContextoSesion ctx, Function<DSLContext, R> paso) {
        return transaccion.execute(t -> datos.conContexto(ctx, paso::apply));
    }
}
