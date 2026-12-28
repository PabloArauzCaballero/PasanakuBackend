package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.CierreDeClave;
import bo.aportaya.nucleofinanciero.dominio.CierreDeClave.Cerrada;
import bo.aportaya.nucleofinanciero.dominio.CierreDeClave.Hecha;
import bo.aportaya.nucleofinanciero.infraestructura.AlcanceDeClave;
import bo.aportaya.nucleofinanciero.infraestructura.ClaveCerradaRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Condicion 194 · quien no recibio respuesta pregunta con la misma clave. Si la operacion existe, dice como esta; si no, cierra la
 * clave, y el pedido demorado que llegue despues se rechaza. **Preguntar cierra**: por eso se pregunta recien cuando el pedido ya no
 * puede estar corriendo.
 *
 * <p>Toma el mismo candado que la operacion: la que lo tomo primero termina primero, y nunca se cierra algo ya hecho. Solo mira lo
 * propio, asi que la clave de otra persona contesta igual que una que no existe.
 */
@Service
public class CerrarClave {

    public enum Operacion {
        RETIRO,
        TRANSFERENCIA,
        PAGO_QR
    }

    private static final CodigoError EN_CURSO = CodigoError.de(0, 2);
    private static final String ENTRE_PERSONAS = "TRANSFERENCIA_P2P";
    private static final String A_UN_NEGOCIO = CU13PagarAlAliado.ORIGEN;

    private final Datos datos;
    private final CuentaBilleteraRepositorio cuentas;
    private final ClaveCerradaRepositorio claves;

    public CerrarClave(Datos datos, CuentaBilleteraRepositorio cuentas, ClaveCerradaRepositorio claves) {
        this.datos = datos;
        this.cuentas = cuentas;
        this.claves = claves;
    }

    @Transactional
    public CierreDeClave dePersona(UUID cuentaId, Operacion operacion, String clave, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            cuentas.ver(dsl, cuentaId)
                    .filter(c -> ctx.usuarioId().equals(c.usuarioId()))
                    .orElseThrow(() -> new ConsultarRetiro.RetiroNoEncontrado(cuentaId));
            return switch (operacion) {
                case RETIRO -> cerrar(dsl, List.of(retiro(cuentaId, clave)), ctx);
                case TRANSFERENCIA -> cerrar(dsl, List.of(transaccion(ENTRE_PERSONAS, clave, ctx)), ctx);
                // Quien no recibio respuesta no sabe si ese QR era de una persona o de un negocio.
                case PAGO_QR ->
                    cerrar(
                            dsl,
                            List.of(transaccion(ENTRE_PERSONAS, clave, ctx), transaccion(A_UN_NEGOCIO, clave, ctx)),
                            ctx);
            };
        });
    }

    /** El retiro de un negocio. Quien llama ya comprobo que la persona puede retirar por el. */
    @Transactional
    public CierreDeClave deRetiroDeNegocio(UUID cuentaId, String clave, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> cerrar(dsl, List.of(retiro(cuentaId, clave)), ctx));
    }

    private CierreDeClave cerrar(DSLContext sesion, List<Donde> donde, ContextoSesion ctx) {
        return Datos.comoSistema(sesion, () -> {
            for (Donde d : donde) {
                if (!claves.tomar(sesion, d.alcance())) {
                    throw new ConflictoDeEstado(
                            EN_CURSO, "Ese pedido se esta procesando. Volve a preguntar en unos segundos.");
                }
            }
            for (Donde d : donde) {
                Optional<Hecha> hecha = d.buscar().apply(sesion);
                if (hecha.isPresent()) {
                    return hecha.get();
                }
            }
            donde.forEach(d -> claves.cerrar(sesion, d.alcance(), ctx.usuarioId()));
            return new Cerrada();
        });
    }

    private Donde retiro(UUID cuentaId, String clave) {
        return new Donde(AlcanceDeClave.deRetiro(cuentaId, clave), dsl -> claves.retiro(dsl, cuentaId, clave));
    }

    private Donde transaccion(String origen, String clave, ContextoSesion ctx) {
        return new Donde(
                AlcanceDeClave.deTransaccion(Optional.of(ctx.usuarioId()), origen, clave),
                dsl -> claves.transaccion(dsl, ctx.usuarioId(), origen, clave));
    }

    private record Donde(AlcanceDeClave alcance, Function<DSLContext, Optional<Hecha>> buscar) {}
}
