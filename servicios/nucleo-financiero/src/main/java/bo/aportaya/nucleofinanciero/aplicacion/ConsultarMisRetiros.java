package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRetiro.RetiroNoEncontrado;
import bo.aportaya.nucleofinanciero.dominio.MiRetiro;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.MisRetirosRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRetiroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-11 · lo que la persona ve de sus retiros. Solo el titular: una billetera o una orden ajena responde 404, igual que una
 * que no existe (BOLA, regla 90.1.3); la politica de fila lo vuelve a exigir en la base.
 */
@Service
public class ConsultarMisRetiros {

    private final Datos datos;
    private final CuentaBilleteraRepositorio cuentas;
    private final OrdenRetiroRepositorio ordenes;
    private final MisRetirosRepositorio retiros;

    public ConsultarMisRetiros(
            Datos datos,
            CuentaBilleteraRepositorio cuentas,
            OrdenRetiroRepositorio ordenes,
            MisRetirosRepositorio retiros) {
        this.datos = datos;
        this.cuentas = cuentas;
        this.ordenes = ordenes;
        this.retiros = retiros;
    }

    @Transactional(readOnly = true)
    public Pagina listar(UUID cuentaId, int limite, Optional<String> cursor, ContextoSesion ctx) {
        var despuesDe = cursor.map(ConsultarMisRetiros::leer);
        return datos.conContexto(ctx, dsl -> {
            exigirPropia(dsl, cuentaId, cuentaId, ctx);
            var filas = retiros.de(dsl, cuentaId, despuesDe, limite + 1);
            if (filas.size() <= limite) {
                return new Pagina(filas, Optional.empty());
            }
            var pagina = List.copyOf(filas.subList(0, limite));
            return new Pagina(pagina, Optional.of(escribir(pagina.get(limite - 1))));
        });
    }

    @Transactional(readOnly = true)
    public MiRetiro ver(UUID cuentaId, UUID ordenId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            exigirPropia(dsl, cuentaId, ordenId, ctx);
            return ordenes.ver(dsl, ordenId)
                    .filter(o -> cuentaId.equals(o.cuentaId()))
                    .flatMap(o -> retiros.ver(dsl, ordenId))
                    .orElseThrow(() -> new RetiroNoEncontrado(ordenId));
        });
    }

    /** Sin decir la billetera: la resuelve la orden, y tiene que ser de quien pregunta. */
    @Transactional(readOnly = true)
    public MiRetiro verPropio(UUID ordenId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var orden = ordenes.ver(dsl, ordenId).orElseThrow(() -> new RetiroNoEncontrado(ordenId));
            exigirPropia(dsl, orden.cuentaId(), ordenId, ctx);
            return retiros.ver(dsl, ordenId).orElseThrow(() -> new RetiroNoEncontrado(ordenId));
        });
    }

    private void exigirPropia(DSLContext dsl, UUID cuentaId, UUID pedido, ContextoSesion ctx) {
        cuentas.ver(dsl, cuentaId)
                .filter(c -> ctx.usuarioId().equals(c.usuarioId()))
                .orElseThrow(() -> new RetiroNoEncontrado(pedido));
    }

    /** Opaco para que el cliente no arme uno a mano; ilegible es entrada invalida, nunca «desde el principio». */
    private static String escribir(MiRetiro ultimo) {
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString((ultimo.solicitadoEn() + "|" + ultimo.ordenId()).getBytes(StandardCharsets.UTF_8));
    }

    private static MiRetiro.Cursor leer(String opaco) {
        try {
            String[] partes = new String(Base64.getUrlDecoder().decode(opaco), StandardCharsets.UTF_8).split("\\|", 2);
            return new MiRetiro.Cursor(OffsetDateTime.parse(partes[0]), UUID.fromString(partes[1]));
        } catch (RuntimeException ilegible) {
            throw new ErrorDeNegocio(
                    CodigoError.de(11, 20), "El cursor no es valido: pedi la lista desde el principio.");
        }
    }

    public record Pagina(List<MiRetiro> items, Optional<String> proximoCursor) {}
}
