package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.aplicacion.ConsultarExpediente.Descargo;
import bo.aportaya.garantia.aplicacion.ConsultarExpediente.ExpedienteNoEncontrado;
import bo.aportaya.garantia.dominio.Firmeza.Situacion;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio.Expediente;
import bo.aportaya.garantia.infraestructura.LecturaDeExpedientes;
import bo.aportaya.garantia.infraestructura.LecturaDeMisExpedientes;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Condicion 66 (regla 91.4) · lo que la persona necesita para defenderse: sus expedientes, hasta cuando puede responder y
 * en que quedaron.
 *
 * <p>De quien es se decide dos veces: la consulta filtra por la persona de la sesion y la politica de fila tambien. Uno
 * ajeno responde igual que uno inexistente. Recien despues se lee como sistema, porque el imputado no ve
 * {@code sancion} y sin ella su apelacion no aparece (ADR-093). Leer lo propio no deja rastro: {@code RastroDeLectura}
 * registra lecturas de datos de otra persona (D9).
 */
@Service
public class ConsultarMisExpedientes {

    private final Datos datos;
    private final LecturaDeMisExpedientes propios;
    private final LecturaDeExpedientes lecturas;
    private final FirmezaDelExpediente firmeza;
    private final Reloj reloj;
    private final VistoEnLaApp visto;

    public ConsultarMisExpedientes(
            Datos datos,
            LecturaDeMisExpedientes propios,
            LecturaDeExpedientes lecturas,
            FirmezaDelExpediente firmeza,
            Reloj reloj,
            VistoEnLaApp visto) {
        this.datos = datos;
        this.propios = propios;
        this.lecturas = lecturas;
        this.firmeza = firmeza;
        this.reloj = reloj;
        this.visto = visto;
    }

    @Transactional(readOnly = true)
    public Pagina listar(int pagina, int limite, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            var mios = propios.pagina(dsl, ctx.usuarioId(), limite, (pagina - 1) * limite);
            long total = propios.contar(dsl, ctx.usuarioId());
            return Datos.comoSistema(
                    dsl,
                    () -> new Pagina(
                            mios.stream().map(e -> completar(dsl, e, ahora)).toList(), total));
        });
    }

    /** Escribe solo la primera vez que hace falta: abrirlo deja constancia de que se entero ({@link VistoEnLaApp}). */
    @Transactional
    public MiCaso uno(UUID expedienteId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var mio = propios.uno(dsl, expedienteId, ctx.usuarioId()).orElseThrow(ExpedienteNoEncontrado::new);
            return Datos.comoSistema(dsl, () -> {
                visto.anotar(dsl, mio, ctx);
                return completar(dsl, mio, reloj.ahora().atOffset(ZoneOffset.UTC));
            });
        });
    }

    private MiCaso completar(DSLContext dsl, Expediente e, OffsetDateTime ahora) {
        var hechos = firmeza.hechosDe(dsl, e);
        return new MiCaso(
                e.id(),
                e.codigoExpediente(),
                e.tipo(),
                e.montoInvolucrado(),
                e.notificadoEn(),
                e.obligacionId(),
                firmeza.de(dsl, e, ahora),
                hechos.limiteDeDescargo(),
                hechos.limiteDeApelacion(),
                lecturas.evidenciasDe(dsl, e.id()).stream()
                        .map(x -> new MiEvidencia(x.tipo(), x.descripcion(), x.fechaHora()))
                        .toList(),
                lecturas.descargoCompleto(dsl, e.id())
                        .map(d -> new Descargo(
                                d.id(),
                                d.estado(),
                                d.argumento(),
                                d.evidenciasJson(),
                                d.presentadoEn(),
                                d.resolucion(),
                                d.resueltoEn())),
                propios.apelacion(dsl, e.id())
                        .map(a -> new MiApelacion(
                                a.estado(),
                                a.argumento(),
                                a.presentadaEn(),
                                a.resolverAntesDe(),
                                a.resolucion(),
                                a.resueltaEn())));
    }

    /** Los limites son {@code null} mientras no conste el aviso: el plazo no corre (R-GAR-21). */
    public record MiCaso(
            UUID expedienteId,
            String codigoExpediente,
            String tipo,
            Dinero montoInvolucrado,
            OffsetDateTime abiertoEn,
            UUID obligacionId,
            Situacion situacion,
            OffsetDateTime descargoHasta,
            OffsetDateTime apelarHasta,
            List<MiEvidencia> evidencias,
            Optional<Descargo> descargo,
            Optional<MiApelacion> apelacion) {}

    /** Sin la referencia interna del archivo ni su hash. */
    public record MiEvidencia(String tipo, String descripcion, OffsetDateTime fechaHora) {}

    public record MiApelacion(
            String estado,
            String argumento,
            OffsetDateTime presentadaEn,
            OffsetDateTime resolverAntesDe,
            String resolucion,
            OffsetDateTime resueltaEn) {}

    public record Pagina(List<MiCaso> items, long total) {}
}
