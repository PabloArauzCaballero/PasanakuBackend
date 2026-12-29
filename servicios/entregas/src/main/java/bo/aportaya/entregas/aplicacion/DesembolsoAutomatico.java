package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.dominio.puertos.MedidaDeCuenta;
import bo.aportaya.entregas.dominio.puertos.ProveedorDeLasOrdenes;
import bo.aportaya.entregas.infraestructura.CuentaDestinoRepositorio;
import bo.aportaya.entregas.infraestructura.EntregaRepositorio;
import bo.aportaya.entregas.infraestructura.PagosAPersonaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

/**
 * H3.S2.M1 (supuesto a confirmar con Pablo) · lo que sigue al fondeo, hecho por el actor SISTEMA: autorizar la entrega y
 * emitir su orden de desembolso, sin persona, segundo factor ni cuatro ojos. Se encadena desde {@link EntregaAutomatica}
 * y conserva todas las barreras de DINERO, que no dependen de quien firma:
 *
 * <ol>
 *   <li>la cuenta es la VERIFICADA del beneficiario y tiene que estar fuera de su enfriamiento (regla 91.3.3): si no hay
 *       una apta, la orden ESPERA y no se autoriza nada;
 *   <li>una medida vigente sobre el beneficiario retiene el pago (se pregunta a identidad FUERA de toda transaccion), y tambien si no
 *       tiene salidas ({@link AplicarSalidasDePersona});
 *   <li>el recaudo del periodo se vuelve a preguntar a {@code aportes} justo antes de emitir (EJEC-20b): si ya no esta
 *       completo, no se ordena el pago;
 *   <li>una sola orden viva por entrega y la clave {@code desembolso-auto-<periodoId>}: repetir el paso no duplica nada.
 * </ol>
 *
 * <p>La acreditacion NO es de este paso: el desembolso se acredita solo con el aviso FIRMADO del proveedor
 * ({@link CU28RecibirAvisoDelProveedor}). Lo que el proveedor rechace o no conteste lo decide una persona (la
 * reemision tras un rechazo definitivo es DECISION_REQUIRED).
 */
@Service
@ConditionalOnProperty(name = "aportaya.entrega-automatica.habilitada", havingValue = "true")
public class DesembolsoAutomatico {

    private static final Logger BITACORA = LoggerFactory.getLogger(DesembolsoAutomatico.class);

    public enum Resultado {
        ORDENADA,
        YA_ORDENADA,
        ESPERA_DESTINO,
        ESPERA_PROVEEDOR,
        ESPERA_MEDIDA,
        ESPERA_VALIDACION,
        ESPERA_APORTES,
        /** Identidad no contesto si hay una medida sobre la persona. */
        ESPERA_IDENTIDAD,
        SIN_RECAUDO,
        /** El turno ya no tiene dueño: la plata queda en el grupo. */
        SIN_TITULAR,
        /** Una persona la anulo, la rechazo o se revirtio: el sistema no insiste. */
        CERRADA_POR_UNA_PERSONA
    }

    private static final Set<String> YA_PAGADA = Set.of("ENTREGADA", "CONFIRMADA", "EN_PROCESO_DESEMBOLSO");
    private static final Set<String> CERRADA = Set.of("ANULADA", "RECHAZADA_POR_BENEFICIARIO", "REVERSADA");

    private record Destino(
            String estado,
            Optional<UUID> beneficiario,
            Optional<CuentaDestinoRepositorio.Cuenta> cuenta,
            boolean habilitado) {}

    private final Datos datos;
    private final TransactionOperations transaccion;
    private final EntregaRepositorio entregas;
    private final CuentaDestinoRepositorio cuentas;
    private final MedidaDeCuenta medidas;
    private final ProveedorDeLasOrdenes proveedores;
    private final CU22LiquidarEntrega autorizacion;
    private final CU28EmitirDesembolso emision;
    private final Reloj reloj;

    public DesembolsoAutomatico(
            Datos datos,
            TransactionOperations transaccion,
            EntregaRepositorio entregas,
            CuentaDestinoRepositorio cuentas,
            MedidaDeCuenta medidas,
            ProveedorDeLasOrdenes proveedores,
            CU22LiquidarEntrega autorizacion,
            CU28EmitirDesembolso emision,
            Reloj reloj) {
        this.datos = datos;
        this.transaccion = transaccion;
        this.entregas = entregas;
        this.cuentas = cuentas;
        this.medidas = medidas;
        this.proveedores = proveedores;
        this.autorizacion = autorizacion;
        this.emision = emision;
        this.reloj = reloj;
    }

    /**
     * Un paso: de la entrega fondeada a la orden enviada. Repetirlo es seguro (clave y estado). Un codigo que no se
     * espera aca sale como vino: {@link EntregaAutomatica} decide si es definitivo.
     */
    public Resultado avanzar(UUID entregaId, UUID periodoId, String metodo, String correlacion) {
        var ctx = PasosDeEntregaAutomatica.contexto(correlacion);
        var proveedor = proveedores.para(metodo);
        if (proveedor.isEmpty()) {
            return espera(Resultado.ESPERA_PROVEEDOR, periodoId);
        }
        var destino = transaccion.execute(t -> datos.conContexto(ctx, dsl -> mirar(dsl, entregaId)));
        if (destino == null) {
            throw new ErrorDeNegocio(CodigoError.de(28, 1), "Esa entrega no existe.");
        }
        if (YA_PAGADA.contains(destino.estado())) {
            return Resultado.YA_ORDENADA;
        }
        if (CERRADA.contains(destino.estado())) {
            return Resultado.CERRADA_POR_UNA_PERSONA;
        }
        if (destino.cuenta().isEmpty()) {
            return espera(Resultado.ESPERA_DESTINO, periodoId);
        }
        // Las dos causas se ven igual: el turno espera.
        if (!destino.habilitado()) {
            return espera(Resultado.ESPERA_MEDIDA, periodoId);
        }
        switch (medidas.consultar(destino.beneficiario().orElseThrow())) {
            case RETENIDA -> {
                return espera(Resultado.ESPERA_MEDIDA, periodoId);
            }
            case SIN_RESPUESTA -> {
                return espera(Resultado.ESPERA_IDENTIDAD, periodoId);
            }
            case LIBRE -> {}
        }
        try {
            if (!"AUTORIZADA".equals(destino.estado())) {
                autorizacion.autorizarPorSistema(entregaId, ctx);
            }
            var salida = emision.emitirPorSistema(
                    new CU28EmitirDesembolso.EntradaOrden(
                            entregaId,
                            proveedor.get(),
                            destino.cuenta().get().id(),
                            "Entrega del pozo del periodo " + periodoId,
                            "desembolso-auto-" + periodoId,
                            false,
                            null),
                    ctx);
            return salida.esNueva() ? Resultado.ORDENADA : Resultado.YA_ORDENADA;
        } catch (ErrorDeNegocio e) {
            return traducir(e, periodoId);
        }
    }

    private Destino mirar(org.jooq.DSLContext dsl, UUID entregaId) {
        var entrega = entregas.ver(dsl, entregaId).orElse(null);
        if (entrega == null) {
            return null;
        }
        var beneficiario = entregas.usuarioBeneficiario(dsl, entregaId);
        var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        var cuenta = beneficiario.flatMap(
                b -> cuentas.aptaDe(dsl, b, entrega.neto().moneda().name(), ahora));
        boolean habilitado = beneficiario
                .map(b -> PagosAPersonaRepositorio.habilitados(dsl, b))
                .orElse(true);
        return new Destino(entrega.estado(), beneficiario, cuenta, habilitado);
    }

    /** Lo reintentable espera (el barrido lo retoma); lo que cambia la cifra no avanza; el resto lo decide la saga. */
    private Resultado traducir(ErrorDeNegocio e, UUID periodoId) {
        CodigoError c = e.codigo();
        if (c.equals(CodigoError.de(28, 2)) || c.equals(CodigoError.de(28, 13))) {
            return espera(Resultado.ESPERA_DESTINO, periodoId);
        }
        if (c.equals(CodigoError.de(28, 8))) {
            return espera(Resultado.ESPERA_MEDIDA, periodoId);
        }
        if (c.equals(CodigoError.de(22, 2))) {
            return espera(Resultado.ESPERA_VALIDACION, periodoId);
        }
        if (c.equals(CodigoError.de(28, 24)) || c.equals(CodigoError.de(28, 27))) {
            return espera(Resultado.ESPERA_APORTES, periodoId);
        }
        if (c.equals(CodigoError.de(28, 26))) {
            return Resultado.SIN_TITULAR;
        }
        if (c.equals(CodigoError.de(28, 23))) {
            BITACORA.warn(
                    "desembolso automatico del periodo {}: el recaudo ya no esta completo, no se ordena el pago",
                    periodoId);
            return Resultado.SIN_RECAUDO;
        }
        if (c.equals(OrdenVivaExistente.CODIGO)) {
            return Resultado.YA_ORDENADA;
        }
        throw e;
    }

    private static Resultado espera(Resultado motivo, UUID periodoId) {
        BITACORA.info("desembolso automatico del periodo {}: espera ({})", periodoId, motivo);
        return motivo;
    }
}
