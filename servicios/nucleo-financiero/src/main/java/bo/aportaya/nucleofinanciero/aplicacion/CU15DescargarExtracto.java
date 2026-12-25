package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.ArmarExtracto.Armado;
import bo.aportaya.nucleofinanciero.dominio.CodigoDeComprobacion;
import bo.aportaya.nucleofinanciero.dominio.puertos.DibujanteDeQr;
import bo.aportaya.nucleofinanciero.dominio.puertos.NombreDelTitular;
import bo.aportaya.nucleofinanciero.infraestructura.EmisionDeExtractoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.EmisionDeExtractoRepositorio.Emision;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.documentos.CsvDeDocumento;
import bo.aportaya.plataforma.documentos.DemasiadosDocumentosALaVez;
import bo.aportaya.plataforma.documentos.DocumentoDemasiadoLargo;
import bo.aportaya.plataforma.documentos.EscritorDeDocumento;
import bo.aportaya.plataforma.documentos.GeneracionDemasiadoLenta;
import bo.aportaya.plataforma.documentos.PdfDeDocumento;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.io.ByteArrayOutputStream;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-15 · Bajar el extracto en PDF o CSV, y comprobar despues que es autentico.
 *
 * <p>El archivo se genera fuera de toda transaccion (tarda, y tendria tomada una conexion) y se entrega recien cuando su
 * constancia quedo escrita: un extracto que anda por ahi sin constancia no se podria comprobar.
 */
@Service
public class CU15DescargarExtracto {

    private static final int REINTENTAR_EN_SEGUNDOS = 5;
    private static final int REINTENTAR_SIN_NOMBRE_EN_SEGUNDOS = 60;

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final ArmarExtracto armar;
    private final EmisionDeExtractoRepositorio emisiones;
    private final DibujanteDeQr qr;
    private final NombreDelTitular nombres;
    private final Outbox outbox;
    private final Reloj reloj;
    private final int maximoDePaginas;
    private final SecureRandom azar = new SecureRandom();

    public CU15DescargarExtracto(
            Datos datos,
            PlatformTransactionManager manager,
            ArmarExtracto armar,
            EmisionDeExtractoRepositorio emisiones,
            DibujanteDeQr qr,
            NombreDelTitular nombres,
            Outbox outbox,
            Reloj reloj,
            @Value("${aportaya.extracto.maximo-de-paginas}") int maximoDePaginas) {
        if (maximoDePaginas <= 0) {
            throw new IllegalStateException("aportaya.extracto.maximo-de-paginas tiene que ser mayor que cero");
        }
        this.datos = datos;
        this.transaccion = new TransactionTemplate(manager);
        this.armar = armar;
        this.emisiones = emisiones;
        this.qr = qr;
        this.nombres = nombres;
        this.outbox = outbox;
        this.reloj = reloj;
        this.maximoDePaginas = maximoDePaginas;
    }

    public Archivo descargar(Pedido pedido, ContextoSesion ctx) {
        Armado armado = armar.armar(pedido.cuentaId(), pedido.desde(), pedido.hasta(), pedido.delegado(), ctx);
        boolean ajena = !armado.titularId().equals(ctx.usuarioId());
        if (ajena && pedido.motivo().isEmpty()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(15, 6), "Para bajar el extracto de otra persona hay que indicar el motivo.");
        }
        if (armado.contradiccion().isPresent()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(15, 2),
                    "No podemos emitir este extracto porque los saldos no coinciden. Ya avisamos para que lo revisen.");
        }

        // Fuera de toda transaccion, y antes de generar nada: un extracto sin nombre no se emite.
        String titular = nombres.de(armado.titularId())
                .orElseThrow(() -> new ServicioNoDisponible(
                        CodigoError.de(15, 8),
                        "No pudimos preparar tu extracto en este momento. Intentá de nuevo más tarde.",
                        REINTENTAR_SIN_NOMBRE_EN_SEGUNDOS));

        Instant ahora = reloj.ahora();
        var codigo = CodigoDeComprobacion.nuevo(azar);
        var salida = new ByteArrayOutputStream();
        var resumen = escribir(pedido.formato(), ctx.usuarioId(), titular, armado, codigo, ahora, salida);

        var emision = new Emision(
                armado.cuentaId(),
                ctx.usuarioId(),
                ajena ? pedido.motivo().map(Enum::name) : Optional.empty(),
                armado.extracto(),
                pedido.formato().name(),
                codigo,
                resumen.huella(),
                ahora.atOffset(ZoneOffset.UTC));
        transaccion.executeWithoutResult(t -> dejarConstancia(emision, armado, pedido.ipOrigen(), ctx));
        return new Archivo(nombreDe(pedido), pedido.formato(), salida.toByteArray());
    }

    /** Sin sesion: quien trae el codigo solo sabe si lo emitimos, cuando y de que periodo. */
    public Optional<Comprobado> comprobar(String texto, ContextoSesion sistema) {
        return CodigoDeComprobacion.leido(texto)
                .flatMap(codigo ->
                        transaccion.execute(t -> datos.conContexto(sistema, dsl -> emisiones.porCodigo(dsl, codigo))))
                .map(e -> new Comprobado(e.emitidoEn(), e.desde(), e.hasta(), e.huellaDelArchivo()));
    }

    private EscritorDeDocumento.Resumen escribir(
            Formato formato,
            UUID solicitante,
            String titular,
            Armado armado,
            CodigoDeComprobacion codigo,
            Instant ahora,
            ByteArrayOutputStream salida) {
        var documento = DocumentoDeExtracto.de(titular, armado, codigo, qr.dibujar(codigo), ahora);
        var escritor = formato == Formato.PDF
                ? PdfDeDocumento.para(solicitante, maximoDePaginas)
                : CsvDeDocumento.paraPersonas();
        try {
            return escritor.escribir(documento, DocumentoDeExtracto.filas(armado.extracto()), salida);
        } catch (DocumentoDemasiadoLargo | GeneracionDemasiadoLenta largo) {
            throw new ErrorDeNegocio(
                    CodigoError.de(15, 5),
                    "El período no entra en un PDF: pedilo por mes, o bajalo completo en planilla (CSV).");
        } catch (DemasiadosDocumentosALaVez ocupado) {
            throw new ServicioNoDisponible(
                    CodigoError.de(15, 7),
                    "Ya estamos preparando otro extracto. Probá de nuevo en unos segundos.",
                    REINTENTAR_EN_SEGUNDOS);
        }
    }

    private void dejarConstancia(Emision emision, Armado armado, String ip, ContextoSesion ctx) {
        datos.conContexto(ctx, dsl -> {
            // Regla 90.2.7: el rastro va en la misma transaccion que la constancia; sin rastro no hay archivo.
            emision.motivoDeTercero()
                    .ifPresent(motivo -> emisiones.registrarDescargaAjena(
                            dsl,
                            ctx.usuarioId(),
                            armado.titularId(),
                            motivo,
                            armado.extracto().lineas().size(),
                            ip,
                            emision.emitidoEn()));
            emisiones.registrar(dsl, emision);
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "nucleo_financiero.extracto_emitido",
                            "cuenta_billetera",
                            armado.cuentaId(),
                            Map.of(
                                    "desde", armado.extracto().desde().toString(),
                                    "hasta", armado.extracto().hasta().toString()),
                            UUID.fromString(ctx.traza().id())));
            return null;
        });
    }

    /** Sin nombre ni numero de cuenta: el archivo queda en la carpeta de descargas de cualquiera. */
    private static String nombreDe(Pedido p) {
        return "extracto-aportaya-" + p.desde() + "-a-" + p.hasta() + "."
                + p.formato().name().toLowerCase(java.util.Locale.ROOT);
    }

    public enum Formato {
        PDF,
        CSV
    }

    /** Por que un operador baja el extracto de otro. Lista cerrada: el rastro no guarda texto libre. */
    public enum Motivo {
        RECLAMO,
        REQUERIMIENTO_AUTORIDAD,
        PEDIDO_DEL_TITULAR,
        CONTROL_INTERNO
    }

    /** @param delegado si el token trae el permiso de ver cuentas de terceros; nunca sale del cuerpo del pedido */
    public record Pedido(
            UUID cuentaId,
            LocalDate desde,
            LocalDate hasta,
            Formato formato,
            Optional<Motivo> motivo,
            boolean delegado,
            String ipOrigen) {}

    @SuppressWarnings("ArrayRecordComponent")
    public record Archivo(String nombre, Formato formato, byte[] contenido) {}

    /** Lo que se le dice a quien trae un codigo que emitimos. */
    public record Comprobado(OffsetDateTime emitidoEn, LocalDate desde, LocalDate hasta, String huellaDelArchivo) {}
}
