package bo.aportaya.conversaciones.aplicacion.soporte;

import bo.aportaya.conversaciones.aplicacion.chat.TransaccionDelChat;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaRespuesta;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaVersion;
import bo.aportaya.conversaciones.dominio.soporte.ErroresDeSoporte;
import bo.aportaya.conversaciones.generado.tables.records.RespuestaGuardadaRecord;
import bo.aportaya.conversaciones.generado.tables.records.VersionRespuestaGuardadaRecord;
import bo.aportaya.conversaciones.infraestructura.soporte.OperadorRepositorio;
import bo.aportaya.conversaciones.infraestructura.soporte.RespuestaGuardadaRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;

/**
 * CU-161 · los textos que el equipo reutiliza. Los usa quien atiende; los cambia solo la jefatura de soporte, porque salen
 * a nombre de la empresa, y cada cambio queda con su autor. Nunca se envian solos: el operador los copia a su borrador.
 */
@Service
public class CU161RespuestasGuardadas {

    /** {@code version}: la que el operador estaba viendo; 0 al crear. */
    public record Borrador(String titulo, String texto, String categoria, long version) {}

    public record PaginaDeVersiones(List<VistaVersion> elementos, boolean hayMas) {}

    private final TransaccionDelChat tx;
    private final RespuestaGuardadaRepositorio respuestas;
    private final OperadorRepositorio operadores;
    private final ParametrosDeSoporte parametros;

    public CU161RespuestasGuardadas(
            TransaccionDelChat tx,
            RespuestaGuardadaRepositorio respuestas,
            OperadorRepositorio operadores,
            ParametrosDeSoporte parametros) {
        this.tx = tx;
        this.respuestas = respuestas;
        this.operadores = operadores;
        this.parametros = parametros;
    }

    public List<VistaRespuesta> listar(ContextoSesion ctx) {
        return tx.ejecutar(ctx, dsl -> vistas(dsl, respuestas.activas(dsl), ctx.usuarioId()));
    }

    public VistaRespuesta guardar(UUID id, Borrador b, ContextoSesion ctx) {
        String titulo = b.titulo().strip();
        String texto = b.texto().strip();
        if (titulo.isEmpty() || texto.isEmpty()) {
            throw ErroresDeSoporte.mensajeVacio("Escribi el titulo y el texto.");
        }
        return tx.ejecutar(ctx, dsl -> {
            respuestas.serializar(dsl);
            var r = respuestas.porId(dsl, id).orElse(null);
            boolean activa = r != null && r.getActiva();
            if (activa && mismoContenido(r, titulo, texto, b.categoria())) {
                return vistas(dsl, List.of(r), ctx.usuarioId()).getFirst();
            }
            if (r == null ? b.version() != 0 : !activa || r.getVersion() != b.version()) {
                throw ErroresDeSoporte.respuestaCambiada();
            }
            if (respuestas.tituloEnUso(dsl, titulo, id)) {
                throw ErroresDeSoporte.tituloRepetido();
            }
            var ahora = tx.ahora();
            if (r == null) {
                if (respuestas.cuantasActivas(dsl) >= parametros.maxRespuestasGuardadas()) {
                    throw ErroresDeSoporte.demasiadasRespuestas();
                }
                r = respuestas.nueva(dsl);
                r.setId(id);
                r.setActiva(true);
                r.setCreadaPor(ctx.usuarioId());
                r.setCreadaEn(ahora);
            }
            r.setTitulo(titulo);
            r.setTexto(texto);
            r.setCategoria(b.categoria());
            r.setVersion(b.version() + 1);
            r.setActualizadaPor(ctx.usuarioId());
            r.setActualizadaEn(ahora);
            respuestas.guardar(dsl, r);
            return vistas(dsl, List.of(r), ctx.usuarioId()).getFirst();
        });
    }

    public void archivar(UUID id, ContextoSesion ctx) {
        tx.ejecutar(ctx, dsl -> {
            respuestas.serializar(dsl);
            var r = respuestas.porId(dsl, id).orElseThrow(ErroresDeSoporte::noEncontrado);
            if (r.getActiva()) {
                r.setActiva(false);
                r.setVersion(r.getVersion() + 1);
                r.setActualizadaPor(ctx.usuarioId());
                r.setActualizadaEn(tx.ahora());
                respuestas.guardar(dsl, r);
            }
            return null;
        });
    }

    /** Lo ultimo primero. Trae una de mas para saber si queda otra pagina. */
    public PaginaDeVersiones versiones(UUID id, Long antesDe, int limite, ContextoSesion ctx) {
        return tx.ejecutar(ctx, dsl -> {
            if (respuestas.porId(dsl, id).isEmpty()) {
                throw ErroresDeSoporte.noEncontrado();
            }
            var filas = respuestas.versiones(dsl, id, antesDe, limite + 1);
            var pagina = filas.stream().limit(limite).toList();
            var alias = operadores.alias(
                    dsl,
                    pagina.stream()
                            .map(VersionRespuestaGuardadaRecord::getAutorId)
                            .distinct()
                            .toList());
            var vistas = pagina.stream()
                    .map(v -> new VistaVersion(
                            v.getVersion(),
                            v.getTitulo(),
                            v.getTexto(),
                            v.getCategoria(),
                            v.getActiva(),
                            ArmadoDeTickets.operador(v.getAutorId(), alias, ctx.usuarioId()),
                            v.getOcurridoEn()))
                    .toList();
            return new PaginaDeVersiones(vistas, filas.size() > limite);
        });
    }

    private static boolean mismoContenido(RespuestaGuardadaRecord r, String titulo, String texto, String categoria) {
        return r.getTitulo().equals(titulo)
                && r.getTexto().equals(texto)
                && Objects.equals(r.getCategoria(), categoria);
    }

    private List<VistaRespuesta> vistas(DSLContext dsl, List<RespuestaGuardadaRecord> filas, UUID quienMira) {
        var alias = operadores.alias(
                dsl,
                filas.stream()
                        .map(RespuestaGuardadaRecord::getActualizadaPor)
                        .distinct()
                        .toList());
        return filas.stream()
                .map(r -> new VistaRespuesta(
                        r.getId(),
                        r.getTitulo(),
                        r.getTexto(),
                        r.getCategoria(),
                        r.getVersion(),
                        ArmadoDeTickets.operador(r.getActualizadaPor(), alias, quienMira),
                        r.getActualizadaEn()))
                .toList();
    }
}
