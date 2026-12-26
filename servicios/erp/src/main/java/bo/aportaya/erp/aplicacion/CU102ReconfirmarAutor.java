package bo.aportaya.erp.aplicacion;

import bo.aportaya.erp.infraestructura.AutoresRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-102 · Un proveedor, una orden o una factura de antes no dice quien lo cargo, y sin ese dato no se puede probar que
 * aprobar y pagar sean de otras personas (R-CTB-15). Alguien lo revisa y lo reconfirma: desde ahi responde como su autor,
 * y por eso ya no puede aprobarlo ni pagarlo. Nada se da por bueno por antiguo.
 */
@Service
public class CU102ReconfirmarAutor {

    private static final CodigoError NO_ADMITIDA = CodigoError.de(102, 7);

    private final Datos datos;
    private final Reloj reloj;
    private final AutoresRepositorio autores = new AutoresRepositorio();

    public CU102ReconfirmarAutor(Datos datos, Reloj reloj) {
        this.datos = datos;
        this.reloj = reloj;
    }

    @Transactional(readOnly = true)
    public Pagina pendientes(Optional<Tipo> despuesDe, Optional<UUID> despuesDeId, int limite, ContextoSesion ctx) {
        if (despuesDe.isPresent() != despuesDeId.isPresent()) {
            throw new ErrorDeNegocio(CodigoError.de(102, 4), "El cursor va entero: tipo e identificador.");
        }
        var items = datos.conContexto(
                ctx,
                dsl -> autores.pendientes(
                        dsl, despuesDe.map(Tipo::name).orElse(null), despuesDeId.orElse(null), limite));
        return new Pagina(
                items.stream()
                        .map(d -> new Documento(
                                Tipo.valueOf(d.tipo()), d.id(), Optional.ofNullable(d.referencia()), d.razonSocial()))
                        .toList(),
                items.size() == limite);
    }

    @Transactional
    public void reconfirmar(Tipo tipo, UUID documentoId, String motivo, ContextoSesion ctx) {
        if (motivo == null || motivo.isBlank()) {
            throw new ErrorDeNegocio(NO_ADMITIDA, "Falta decir que se reviso.");
        }
        try {
            datos.conContexto(ctx, dsl -> {
                // El mismo pedido repetido por un corte de red ya esta hecho: no es un rechazo.
                if (autores.yaLaReconfirmo(dsl, tipo.name(), documentoId, ctx.usuarioId())) {
                    return null;
                }
                autores.reconfirmar(
                        dsl,
                        tipo.name(),
                        documentoId,
                        ctx.usuarioId(),
                        motivo.strip(),
                        reloj.ahora().atOffset(ZoneOffset.UTC));
                return null;
            });
        } catch (org.jooq.exception.DataAccessException | org.springframework.dao.DataAccessException e) {
            // La regla entera vive en la base (existe, no tiene autor, no lo aprobo ni lo pago); aca solo se la
            // explica.
            if (e.getMessage() != null
                    && (e.getMessage().contains("R-CTB-15") || e.getMessage().contains("uq_reconfirmacion_de_autor"))) {
                throw new ErrorDeNegocio(
                        NO_ADMITIDA,
                        "No se puede reconfirmar: ya tiene autor, no existe, o esta persona ya aprobo, pago o cobro con el.");
            }
            throw e;
        }
    }

    public enum Tipo {
        PROVEEDOR,
        ORDEN,
        FACTURA,
        PRESUPUESTO,
        CUENTA_POR_COBRAR
    }

    public record Documento(Tipo tipo, UUID id, Optional<String> referencia, String razonSocial) {}

    public record Pagina(List<Documento> items, boolean hayMas) {}
}
