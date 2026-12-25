package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.TextoDePermisoDeAvisos;
import bo.aportaya.identidad.infraestructura.PermisoDeAvisosRepositorio;
import bo.aportaya.identidad.infraestructura.PermisoDeAvisosRepositorio.Constancia;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-181 · la persona permite o retira los avisos comerciales en su telefono. Apagado mientras no lo permita.
 *
 * <p>Permitir exige la version del texto que se le mostro; retirar no exige nada (App Store 4.5.4: dejar de recibir tiene
 * que ser tan facil como empezar). La constancia y el hecho para {@code notificaciones} van en una transaccion (outbox).
 * Repetir la misma decision no agrega filas ni eventos.
 */
@Service
public class CU181PermitirAvisosComerciales {

    /** El unico canal por el que hoy salen avisos comerciales. */
    public static final String CANAL = "PUSH";

    private static final int LARGO_DEL_AGENTE = 255;

    private final Datos datos;
    private final PermisoDeAvisosRepositorio permisos;
    private final Outbox outbox;
    private final Reloj reloj;

    public CU181PermitirAvisosComerciales(
            Datos datos, PermisoDeAvisosRepositorio permisos, Outbox outbox, Reloj reloj) {
        this.datos = datos;
        this.permisos = permisos;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    @Transactional(readOnly = true)
    public Permiso ver(ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> leer(dsl, ctx));
    }

    @Transactional
    public Permiso permitir(String versionLeida, String ip, String agente, ContextoSesion ctx) {
        if (!TextoDePermisoDeAvisos.VERSION.equals(versionLeida)) {
            throw new ConflictoDeEstado(CodigoError.de(181, 2), "El texto cambió. Volvé a leerlo antes de aceptar.");
        }
        return datos.conContexto(ctx, dsl -> {
            permisos.bloquear(dsl, ctx.usuarioId(), CANAL);
            if (permisos.vigente(dsl, ctx.usuarioId(), CANAL).isEmpty()) {
                OffsetDateTime ahora = ahora();
                permisos.otorgar(
                        dsl,
                        new Constancia(
                                ctx.usuarioId(),
                                CANAL,
                                TextoDePermisoDeAvisos.VERSION,
                                TextoDePermisoDeAvisos.HUELLA,
                                ahora,
                                ip,
                                recortado(agente)));
                avisar(dsl, ctx, true, TextoDePermisoDeAvisos.VERSION, ahora);
            }
            return leer(dsl, ctx);
        });
    }

    @Transactional
    public Permiso retirar(ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            permisos.bloquear(dsl, ctx.usuarioId(), CANAL);
            permisos.vigente(dsl, ctx.usuarioId(), CANAL).ifPresent(vigente -> {
                OffsetDateTime ahora = ahora();
                permisos.retirar(dsl, ctx.usuarioId(), CANAL, ahora);
                avisar(dsl, ctx, false, vigente.version(), ahora);
            });
            return leer(dsl, ctx);
        });
    }

    private Permiso leer(DSLContext dsl, ContextoSesion ctx) {
        return new Permiso(
                permisos.vigente(dsl, ctx.usuarioId(), CANAL).map(PermisoDeAvisosRepositorio.Vigente::desde));
    }

    private void avisar(DSLContext dsl, ContextoSesion ctx, boolean otorgado, String version, OffsetDateTime ahora) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "identidad.consentimiento_marketing_cambiado",
                        "consentimiento",
                        ctx.usuarioId(),
                        Map.of(
                                "usuarioId", ctx.usuarioId().toString(),
                                "canal", CANAL,
                                "otorgado", otorgado,
                                "versionTexto", version,
                                "ocurridoEn", ahora.toString()),
                        UUID.fromString(ctx.traza().id())));
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().truncatedTo(ChronoUnit.MICROS).atOffset(ZoneOffset.UTC);
    }

    private static String recortado(String agente) {
        String valor = agente == null || agente.isBlank() ? "desconocido" : agente;
        return valor.length() <= LARGO_DEL_AGENTE ? valor : valor.substring(0, LARGO_DEL_AGENTE);
    }

    /** {@code desde} vacio: no lo permitio, o lo retiro. */
    public record Permiso(Optional<OffsetDateTime> desde) {}
}
