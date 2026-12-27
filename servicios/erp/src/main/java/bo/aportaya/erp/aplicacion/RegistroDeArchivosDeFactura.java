package bo.aportaya.erp.aplicacion;

import bo.aportaya.erp.infraestructura.ArchivosDeFacturaRepositorio;
import bo.aportaya.erp.infraestructura.ArchivosDeFacturaRepositorio.Archivo;
import bo.aportaya.erp.infraestructura.BitacoraDeAccesos;
import bo.aportaya.erp.infraestructura.BitacoraDeAccesos.Accion;
import bo.aportaya.erp.infraestructura.BitacoraDeAccesos.Entidad;
import bo.aportaya.plataforma.archivos.ArchivoGuardado;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** CU-212 · Lo que pasa en la base, en transacciones cortas. Bean aparte: {@code @Transactional} lo aplica el proxy. */
@Service
public class RegistroDeArchivosDeFactura {

    private final Datos datos;
    private final ArchivosDeFacturaRepositorio archivos;
    private final BitacoraDeAccesos bitacora;
    private final Reloj reloj;

    public RegistroDeArchivosDeFactura(
            Datos datos, ArchivosDeFacturaRepositorio archivos, BitacoraDeAccesos bitacora, Reloj reloj) {
        this.datos = datos;
        this.archivos = archivos;
        this.bitacora = bitacora;
        this.reloj = reloj;
    }

    /**
     * Antes de subir ocho megas: los archivos de la factura si este ya es uno de ellos, vacio si hay que guardarlo. La base repite
     * los rechazos bajo el candado de la factura.
     */
    @Transactional(readOnly = true)
    public Optional<List<Archivo>> siYaEsta(UUID facturaId, String huella, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var factura = existente(dsl, facturaId);
            if (factura.anulada()) {
                throw anulada();
            }
            var subidos = archivos.de(dsl, facturaId);
            if (subidos.stream().anyMatch(a -> a.hash().equals(huella))) {
                return Optional.of(subidos);
            }
            if (factura.llena()) {
                throw lleno();
            }
            return Optional.empty();
        });
    }

    @Transactional
    public List<Archivo> anotar(UUID facturaId, ArchivoGuardado guardado, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            try {
                archivos.anotar(dsl, facturaId, guardado, ctx.usuarioId(), ahora());
            } catch (org.jooq.exception.DataAccessException | org.springframework.dao.DataAccessException e) {
                if (String.valueOf(e.getMessage()).contains("ya tiene cinco archivos")) {
                    throw lleno();
                }
                if (String.valueOf(e.getMessage()).contains("está anulada y no recibe archivos")) {
                    throw anulada();
                }
                throw e;
            }
            return archivos.de(dsl, facturaId);
        });
    }

    @Transactional(readOnly = true)
    public List<Archivo> listar(UUID facturaId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            existente(dsl, facturaId);
            return archivos.de(dsl, facturaId);
        });
    }

    @Transactional(readOnly = true)
    public Pedido paraDescargar(UUID facturaId, UUID archivoId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var factura = existente(dsl, facturaId);
            // El archivo se busca dentro de ESA factura: el de otra no existe por aca.
            return archivos.de(dsl, facturaId).stream()
                    .filter(a -> a.id().equals(archivoId))
                    .findFirst()
                    .map(a -> new Pedido(factura.numero(), a))
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(212, 1), "Ese archivo no existe."));
        });
    }

    /** Quien lo descargo queda en la bitacora (regla 90.2.7). */
    @Transactional
    public void dejarRastro(UUID archivoId, ContextoSesion ctx) {
        datos.conContexto(ctx, dsl -> {
            bitacora.registrar(dsl, Entidad.ARCHIVO_DE_FACTURA, archivoId, Accion.EXPORTACION, ctx, ahora());
            return null;
        });
    }

    private ArchivosDeFacturaRepositorio.Factura existente(DSLContext dsl, UUID facturaId) {
        return archivos.factura(dsl, facturaId)
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(212, 1), "Esa factura no existe."));
    }

    private static ErrorDeNegocio anulada() {
        return new ErrorDeNegocio(CodigoError.de(212, 1), "La factura esta anulada: no recibe archivos.");
    }

    private static ErrorDeNegocio lleno() {
        return new ErrorDeNegocio(CodigoError.de(212, 3), "Esa factura ya tiene cinco archivos.");
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }

    public record Pedido(String numeroFactura, Archivo archivo) {}
}
