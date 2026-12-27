package bo.aportaya.auditoria.aplicacion;

import bo.aportaya.auditoria.dominio.EstadoDeError;
import bo.aportaya.auditoria.dominio.GrupoDeErrores;
import bo.aportaya.auditoria.infraestructura.BitacoraRepositorio;
import bo.aportaya.auditoria.infraestructura.GruposDeErroresRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** CU-190 · Lista los errores agrupados y cambia su estado. El cambio y su rastro comparten transaccion. */
@Service
public class CU190AtenderErroresDeClientes {

    static final CodigoError CAMBIO_NO_ADMITIDO = CodigoError.de(190, 1);
    static final CodigoError ERROR_CAMBIO_DE_ESTADO = CodigoError.de(190, 2);
    static final CodigoError ERROR_INEXISTENTE = CodigoError.de(190, 3);

    private static final int VERSIONES = 20;
    private static final int TRAZAS = 10;

    private final Datos datos;
    private final GruposDeErroresRepositorio grupos;
    private final BitacoraRepositorio bitacora;
    private final Reloj reloj;

    public CU190AtenderErroresDeClientes(
            Datos datos, GruposDeErroresRepositorio grupos, BitacoraRepositorio bitacora, Reloj reloj) {
        this.datos = datos;
        this.grupos = grupos;
        this.bitacora = bitacora;
        this.reloj = reloj;
    }

    @Transactional(readOnly = true)
    public GrupoDeErrores.Pagina listar(
            Optional<String> estado, Optional<String> superficie, int pagina, int limite, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> grupos.listar(dsl, estado, superficie, pagina, limite));
    }

    @Transactional(readOnly = true)
    public GrupoDeErrores.Ficha ficha(UUID id, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> grupos.ficha(dsl, id, VERSIONES, TRAZAS))
                .orElseThrow(ErrorInexistente::new);
    }

    @Transactional
    public GrupoDeErrores.Ficha cambiarEstado(UUID id, String desde, String hacia, String nota, ContextoSesion ctx) {
        if (!EstadoDeError.admite(desde, hacia)) {
            throw new ErrorDeNegocio(
                    CAMBIO_NO_ADMITIDO,
                    "Un error en ese estado no puede pasar al que pediste.",
                    Map.of("desde", desde));
        }
        OffsetDateTime ahora = OffsetDateTime.ofInstant(reloj.ahora(), ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            String actual = grupos.estado(dsl, id).orElseThrow(ErrorInexistente::new);
            if (!grupos.cambiarEstado(dsl, id, desde, hacia, ahora)) {
                throw new ConflictoDeEstado(
                        ERROR_CAMBIO_DE_ESTADO,
                        "Este error cambió de estado mientras lo mirabas. Actualizá la lista.",
                        Map.of("estadoActual", actual));
            }
            bitacora.registrarCambioDeCatalogo(
                    dsl,
                    "grupo_error_cliente",
                    id,
                    "CAMBIO_ESTADO",
                    ctx.usuarioId(),
                    ctx.rol(),
                    correlacion(ctx),
                    "{\"estado\":\"" + desde + "\"}",
                    "{\"estado\":\"" + hacia + "\"}",
                    nota,
                    ahora);
            return grupos.ficha(dsl, id, VERSIONES, TRAZAS).orElseThrow(ErrorInexistente::new);
        });
    }

    private static UUID correlacion(ContextoSesion ctx) {
        try {
            return UUID.fromString(ctx.traza().id());
        } catch (IllegalArgumentException noEsUuid) {
            return UUID.nameUUIDFromBytes(ctx.traza().id().getBytes(StandardCharsets.UTF_8));
        }
    }

    static final class ErrorInexistente extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        ErrorInexistente() {
            super(ERROR_INEXISTENTE, "No existe ese error.");
        }

        @Override
        public int estadoHttp() {
            return 404;
        }
    }
}
