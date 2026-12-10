package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.dominio.puertos.MedidaDeCuenta;
import bo.aportaya.entregas.infraestructura.CuentaDestinoRepositorio;
import bo.aportaya.entregas.infraestructura.EntregaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

/**
 * H3.S2.M1 · del pozo completo al proveedor SIN pasos humanos: tras el fondeo, el sistema autoriza la entrega y emite la orden
 * de desembolso; el proveedor la acredita despues por su aviso firmado ({@link CU28RecibirAvisoDelProveedor}).
 *
 * <p>Decision de producto, supuesto <b>a confirmar con Pablo</b> (H2.S1.M8: la aprobacion humana y los cuatro ojos de la
 * entrega son eliminables): ya no hay autorizador ni emisor persona. Lo que NO se elimina es ninguna regla de negocio: todas
 * las precondiciones de {@link CondicionesDeEmision} siguen vivas y las ejecuta el mismo codigo (entrega autorizada y con
 * pozo completo y reservado, el recaudo vigente segun {@code aportes}, la cuenta VERIFICADA y del beneficiario, fuera del
 * enfriamiento, sin medida vigente, una sola orden viva, sin pago sin conciliar). Sin persona de por medio, {@code autorizada_por}
 * y {@code ejecutada_por} quedan NULL (las columnas lo admiten y {@code ck_entrega_segregacion} lo acepta) y el historial dice
 * que la autorizo el proceso automatico. Son dos procesos del sistema distintos (autoriza y emite) para la traza.
 *
 * <p>Idempotente: autorizar una entrega ya autorizada devuelve su estado y emitir con la misma clave devuelve la orden. Si algo
 * no esta listo (sin cuenta verificada, enfriamiento, medida, proveedor sin configurar, aportes sin responder) la entrega
 * ESPERA y la saga reintenta; nada se fuerza. Apagado por omision, igual que la entrega automatica.
 */
@Service
@ConditionalOnProperty(name = "aportaya.entrega-automatica.habilitada", havingValue = "true")
public class DesembolsoAutomatico {

    private static final Logger BITACORA = LoggerFactory.getLogger(DesembolsoAutomatico.class);

    /** Dos procesos del sistema distintos, para la traza: autoriza uno y emite otro. */
    static final UUID PROCESO_AUTORIZA = UUID.fromString("00000000-0000-0000-0000-0000000004a3");

    static final UUID PROCESO_EMITE = UUID.fromString("00000000-0000-0000-0000-0000000004a4");

    public enum Resultado {
        EMITIDA,
        ESPERA_PROVEEDOR,
        ESPERA_CUENTA,
        ESPERA
    }

    private final CU22LiquidarEntrega autorizacion;
    private final CU28EmitirDesembolso emision;
    private final MedidaDeCuenta medidaDeCuenta;
    private final Datos datos;
    private final EntregaRepositorio entregas;
    private final CuentaDestinoRepositorio cuentas;
    private final TransactionOperations transaccion;
    private final Optional<UUID> proveedorId;

    public DesembolsoAutomatico(
            CU22LiquidarEntrega autorizacion,
            CU28EmitirDesembolso emision,
            MedidaDeCuenta medidaDeCuenta,
            Datos datos,
            EntregaRepositorio entregas,
            CuentaDestinoRepositorio cuentas,
            TransactionOperations transaccion,
            @Value("${aportaya.entrega-automatica.proveedor-desembolso-id:}") String proveedorId) {
        this.autorizacion = autorizacion;
        this.emision = emision;
        this.medidaDeCuenta = medidaDeCuenta;
        this.datos = datos;
        this.entregas = entregas;
        this.cuentas = cuentas;
        this.transaccion = transaccion;
        this.proveedorId = proveedorId == null || proveedorId.isBlank()
                ? Optional.empty()
                : Optional.of(UUID.fromString(proveedorId));
    }

    /** Un paso: autoriza y emite. Repetirlo no duplica nada. La medida de la cuenta se pregunta FUERA de toda transaccion. */
    public Resultado disparar(UUID entregaId, String correlacion) {
        if (proveedorId.isEmpty()) {
            BITACORA.info(
                    "desembolso automatico de la entrega {}: falta el proveedor de desembolso configurado", entregaId);
            return Resultado.ESPERA_PROVEEDOR;
        }
        var traza = new Traza(correlacion);
        var ctxAutoriza = ContextoSesion.deSistema(PROCESO_AUTORIZA, traza);
        var ctxEmite = ContextoSesion.deSistema(PROCESO_EMITE, traza);
        try {
            var cuenta = transaccion.execute(t -> cuentaDelBeneficiario(entregaId, ctxEmite));
            if (cuenta.isEmpty()) {
                BITACORA.info(
                        "desembolso automatico de la entrega {}: el beneficiario no tiene cuenta verificada",
                        entregaId);
                return Resultado.ESPERA_CUENTA;
            }
            // Cada paso en SU transaccion: la emision pregunta el recaudo a aportes FUERA de toda transaccion.
            transaccion.execute(t -> autorizacion.autorizarSola(entregaId, ctxAutoriza));
            boolean retenida = medidaDeCuenta.retieneEntrega(cuenta.get().usuarioId());
            var salida = emision.emitir(
                    new CU28EmitirDesembolso.EntradaOrden(
                            entregaId,
                            proveedorId.get(),
                            cuenta.get().id(),
                            "Entrega de turno",
                            "emision-auto-" + entregaId,
                            retenida,
                            null),
                    ctxEmite);
            BITACORA.info(
                    "desembolso automatico de la entrega {}: orden {} {}",
                    entregaId,
                    salida.ordenId(),
                    salida.estado());
            return Resultado.EMITIDA;
        } catch (ErrorDeNegocio e) {
            // No esta listo todavia (enfriamiento, medida, recaudo sin confirmar, bloqueante): se espera y se
            // reintenta.
            BITACORA.warn("desembolso automatico de la entrega {}: espera ({})", entregaId, e.codigo());
            return Resultado.ESPERA;
        }
    }

    Optional<CuentaDestinoRepositorio.Cuenta> cuentaDelBeneficiario(UUID entregaId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> entregas.usuarioBeneficiario(dsl, entregaId)
                .flatMap(usuario -> cuentas.principalVerificadaDe(dsl, usuario)));
    }
}
