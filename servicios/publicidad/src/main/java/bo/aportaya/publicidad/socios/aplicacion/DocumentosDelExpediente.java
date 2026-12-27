package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.plataforma.dominio.ArchivoPorLeer;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.socios.dominio.AlmacenDelSocio;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.Actuacion;
import bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.Documento;
import bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.Ficha;
import bo.aportaya.publicidad.socios.dominio.MotivoDeApertura;
import bo.aportaya.publicidad.socios.dominio.TipoRealDeArchivo;
import bo.aportaya.publicidad.socios.infraestructura.CargaDelExpedienteRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.DocumentosDelSocioRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.ExpedienteKybRepositorio;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * CU-143 paso 2 · los documentos del expediente. El tipo se decide por los PRIMEROS BYTES ({@link TipoRealDeArchivo}),
 * nunca por la extension: lo que no es PDF, JPEG ni PNG → 422 AP-CU143-03 y nada se guarda; > 10 MB → 413. El objeto se
 * sube al almacen ANTES de la transaccion (si el almacen no responde: 503 AP-CU143-08, nada en la base); la fila y el
 * reemplazo del VIGENTE anterior (R-PUB-13) van juntos en una transaccion. La misma clave devuelve el mismo documento.
 * La lectura deja rastro en la misma transaccion (regla 90.2.7): los del negocio los baja el operador; el poder y los sueltos
 * pueden traer una cedula y los abre solo Cumplimiento, con motivo.
 */
@Service
public class DocumentosDelExpediente {

    /** 10 MB: el tope del contrato para un documento del expediente (CU-143 2b). */
    public static final int TAMANO_MAXIMO = 10 * 1024 * 1024;

    private static final Set<String> TIPOS = Set.of("NIT", "MATRICULA_SEPREC", "PODER_REPRESENTANTE", "OTRO");
    private static final Set<String> ADMITIDOS =
            Set.of(TipoRealDeArchivo.PDF, TipoRealDeArchivo.JPEG, TipoRealDeArchivo.PNG);

    private final TransaccionDeSocios tx;
    private final ExpedienteKybRepositorio expedientes;
    private final DocumentosDelSocioRepositorio documentos;
    private final CargaDelExpedienteRepositorio carga;
    private final AlmacenDelSocio almacen;
    private final Reloj reloj;

    public DocumentosDelExpediente(
            TransaccionDeSocios tx,
            ExpedienteKybRepositorio expedientes,
            DocumentosDelSocioRepositorio documentos,
            CargaDelExpedienteRepositorio carga,
            AlmacenDelSocio almacen,
            Reloj reloj) {
        this.tx = tx;
        this.expedientes = expedientes;
        this.documentos = documentos;
        this.carga = carga;
        this.almacen = almacen;
        this.reloj = reloj;
    }

    public record Contenido(AlmacenDelSocio.Abierto abierto, String tipoContenido) {
        public Contenido(byte[] datos, String tipoContenido) {
            this(AlmacenDelSocio.Abierto.de(datos), tipoContenido);
        }

        /** El documento entero, para quien lo mira por dentro. Se puede pedir una sola vez. */
        public byte[] datos() {
            return abierto.todo();
        }
    }

    private record Guardado(String claveObjeto, String tipo, int bytes, String huella) {}

    public Documento subir(UUID socioId, String tipo, ArchivoPorLeer archivo, String clave, ContextoSesion ctx) {
        if (tipo == null || !TIPOS.contains(tipo)) {
            throw new ErrorDeSocio(400, "AP-VAL-01", "Tipo de documento desconocido.", Map.of("campo", "tipo"));
        }
        var previo = tx.en(ctx, dsl -> {
            abierto(expedientes.ficha(dsl, socioId).orElseThrow(ErrorDeSocio::noEncontrado));
            return documentos.porClave(dsl, clave);
        });
        if (previo.isPresent()) {
            var p = previo.get();
            if (!p.socioId().equals(socioId) || !p.documento().tipo().equals(tipo)) {
                throw new ErrorDeNegocio(CodigoError.de(143, 2), "Esa clave ya identifica otra operacion.");
            }
            return p.documento();
        }
        if (archivo.vacio()) {
            throw noAdmitido();
        }
        if (archivo.pesaMasDe(TAMANO_MAXIMO)) {
            throw new ErrorDeSocio(413, "AP-VAL-02", "El archivo supera los 10 MB.", Map.of("campo", "archivo"));
        }
        Guardado guardado = archivo.leer(datos -> guardar(socioId, datos));
        UUID id =
                UUID.nameUUIDFromBytes(("documento-socio:" + clave).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        try {
            tx.en(ctx, dsl -> {
                abierto(expedientes.fichaParaDecidir(dsl, socioId).orElseThrow(ErrorDeSocio::noEncontrado));
                documentos.reemplazarVigente(dsl, socioId, tipo);
                documentos.insertar(
                        dsl,
                        id,
                        socioId,
                        tipo,
                        guardado.claveObjeto(),
                        guardado.tipo(),
                        guardado.bytes(),
                        guardado.huella(),
                        ctx.usuarioId(),
                        clave,
                        ahora());
                carga.subirVersion(dsl, socioId, ahora());
                carga.anotar(dsl, socioId, ctx.usuarioId(), Actuacion.DOCUMENTO, ahora());
                return null;
            });
        } catch (RuntimeException falla) {
            if (TransaccionDeSocios.violo(falla, "uq_documento_socio_comercial_clave_idempotencia")
                    || TransaccionDeSocios.violo(falla, "pk_documento_socio_comercial")) {
                // Dos envios con la misma clave a la vez: gano el otro; se devuelve el suyo (el objeto subido queda
                // huerfano en el almacen, sin fila que lo nombre; el barrido de huerfanos es de plataforma).
                return tx.en(ctx, dsl -> documentos.porClave(dsl, clave))
                        .map(DocumentosDelSocioRepositorio.Guardado::documento)
                        .orElseThrow(() -> falla);
            }
            throw falla;
        }
        return tx.en(ctx, dsl -> documentos.deSocio(dsl, socioId, id))
                .map(DocumentosDelSocioRepositorio.Guardado::documento)
                .orElseThrow(ErrorDeSocio::noEncontrado);
    }

    private Guardado guardar(UUID socioId, byte[] datos) {
        String real = TipoRealDeArchivo.de(datos)
                .filter(ADMITIDOS::contains)
                .orElseThrow(DocumentosDelExpediente::noAdmitido);
        try {
            String claveObjeto = almacen.guardar("socios/" + socioId + "/documentos", datos, real);
            return new Guardado(claveObjeto, real, datos.length, sha256(datos));
        } catch (AlmacenDelSocio.AlmacenNoDisponible caido) {
            throw CU143AltaDeSocioConKyb.dependenciaCaida();
        }
    }

    /** Los del negocio (NIT, matricula). Uno que puede traer la cedula de una persona, 403: ver {@link #abrirReservado}. */
    public Contenido descargar(UUID socioId, UUID documentoId, String ip, ContextoSesion ctx) {
        return leer(socioId, documentoId, null, ip, ctx);
    }

    /** Cumplimiento abre cualquiera, con el motivo escrito en el registro de accesos (regla 90.2.7). */
    public Contenido abrirReservado(
            UUID socioId, UUID documentoId, MotivoDeApertura motivo, String ip, ContextoSesion ctx) {
        return leer(socioId, documentoId, motivo.texto(), ip, ctx);
    }

    private Contenido leer(UUID socioId, UUID documentoId, String motivo, String ip, ContextoSesion ctx) {
        var guardado = tx.comoSistema(ctx, dsl -> {
            Ficha f = expedientes.ficha(dsl, socioId).orElseThrow(ErrorDeSocio::noEncontrado);
            var g = documentos.deSocio(dsl, socioId, documentoId).orElseThrow(ErrorDeSocio::noEncontrado);
            if (motivo == null && g.documento().reservado()) {
                throw new ErrorDeSocio(
                        403, "AP-CU143-15", "Ese documento puede traer datos de una persona: lo abre Cumplimiento.");
            }
            UUID afectado = f.representanteLegalId() != null ? f.representanteLegalId() : g.subidoPor();
            documentos.registrarLectura(dsl, ctx.usuarioId(), afectado, ip, documentoId, motivo, ahora());
            return g;
        });
        try {
            return new Contenido(
                    almacen.abrir(guardado.documento().claveObjeto()),
                    guardado.documento().tipoContenido());
        } catch (AlmacenDelSocio.ArchivoInexistente falta) {
            throw ErrorDeSocio.noEncontrado();
        } catch (AlmacenDelSocio.AlmacenNoDisponible caido) {
            throw CU143AltaDeSocioConKyb.dependenciaCaida();
        }
    }

    private static void abierto(Ficha f) {
        if ("APROBADO".equals(f.estado()) || "RECHAZADO".equals(f.estado())) {
            throw ErrorDeSocio.conflicto("AP-CU143-07", "El expediente ya esta resuelto.");
        }
    }

    private static ErrorDeNegocio noAdmitido() {
        return new ErrorDeNegocio(CodigoError.de(143, 3), "Solo se admiten PDF, JPEG o PNG.");
    }

    static String sha256(byte[] datos) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(datos));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }

    private OffsetDateTime ahora() {
        return Objects.requireNonNull(reloj.ahora()).atOffset(ZoneOffset.UTC);
    }
}
