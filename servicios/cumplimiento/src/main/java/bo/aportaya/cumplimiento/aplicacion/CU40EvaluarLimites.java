package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.dominio.ConsumoDeLimites;
import bo.aportaya.cumplimiento.dominio.EvaluacionDeLimites;
import bo.aportaya.cumplimiento.infraestructura.LimiteRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-40 · Evaluar limites antes de una operacion.
 *
 * <p>**Ninguna operacion se aplica sin evaluar limites, y sin limite configurado se
 * deniega** (R-LIM-01). Permitir lo no configurado significa que un olvido en el
 * catalogo abre la puerta de par en par, y ese olvido no se descubre hasta que alguien
 * lo aprovecha.
 *
 * <p>El rechazo dice **cuanto queda disponible**. Alguien que intenta retirar Bs 3.000
 * y tiene 800 puede retirar 800 hoy; decirle solo «excede el limite» lo deja sin saber
 * que hacer, y termina intentando cinco veces.
 *
 * <p>Este servicio **decide, no descuenta**: el consumo lo escribe el nucleo financiero
 * al aplicar la operacion, en su propia transaccion (invariantes 11 y 12).
 *
 * <p>El nivel de la cuenta y lo consumido son de {@code nucleo-financiero} y se le preguntan por contrato
 * ({@link ConsumoDeLimites}, H4.S5.M2, regla 98.1.1) ANTES y FUERA de la transaccion (invariante 6): la red no
 * queda adentro esperando a un tercero. Si el dueno no responde, **se deniega** (AP-CU40-04): «no se pudo saber
 * cuanto consumio» nunca se lee como «no consumio nada» (falla cerrado).
 */
@Service
public class CU40EvaluarLimites {

    private final Datos datos;
    private final LimiteRepositorio limites;
    private final ConsumoDeLimites consumos;
    private final Outbox outbox;
    private final Reloj reloj;
    private final TransactionTemplate transaccion;

    public CU40EvaluarLimites(
            Datos datos,
            LimiteRepositorio limites,
            ConsumoDeLimites consumos,
            Outbox outbox,
            Reloj reloj,
            PlatformTransactionManager transacciones) {
        this.datos = datos;
        this.limites = limites;
        this.consumos = consumos;
        this.outbox = outbox;
        this.reloj = reloj;
        this.transaccion = new TransactionTemplate(transacciones);
    }

    public EvaluacionDeLimites.Veredicto evaluar(EntradaLimite entrada, ContextoSesion ctx) {
        // Fuera de la transaccion: es una llamada de red al dueno del dato (invariante 6).
        var respuesta = consumos.de(entrada.cuentaBilleteraId());
        if (respuesta.estado() == ConsumoDeLimites.Estado.CUENTA_INEXISTENTE) {
            throw new ErrorDeNegocio(CodigoError.de(40, 1), "Esa cuenta de billetera no existe.");
        }
        // AP-CU40-04 · falla cerrado: sin el consumo del dueno no se autoriza nada.
        if (respuesta.estado() == ConsumoDeLimites.Estado.NO_DISPONIBLE) {
            throw new ErrorDeNegocio(
                    CodigoError.de(40, 4),
                    "No se pudo confirmar el consumo de la billetera con el nucleo financiero: se deniega por "
                            + "omision hasta poder evaluarlo.");
        }
        var lectura = respuesta.lectura();
        var hoy = reloj.ahora().atOffset(ZoneOffset.UTC).toLocalDate();

        return transaccion.execute(estado -> datos.conContexto(ctx, dsl -> {
            String nivel = lectura.nivelDebidaDiligencia();

            var conConsumo = limites.conConsumo(dsl, nivel, entrada.concepto(), hoy, lectura.consumos());
            if (conConsumo.stream().anyMatch(t -> !t.monedasCoinciden())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(40, 4),
                        "El consumo informado esta en otra moneda que el limite: se deniega por omision.");
            }
            var topes = conConsumo.stream()
                    .map(t -> new EvaluacionDeLimites.Tope(
                            t.concepto(),
                            t.ventana(),
                            t.montoMaximo(),
                            t.cantidadMaxima(),
                            t.consumido(),
                            t.cantidadConsumida()))
                    .toList();

            var veredicto = EvaluacionDeLimites.evaluar(topes, entrada.monto());

            // La evaluacion queda registrada tanto si permite como si no: sin el rastro,
            // nadie puede reconstruir despues por que una operacion se dejo pasar.
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "cumplimiento.limites_evaluados",
                            "cuenta_billetera",
                            entrada.cuentaBilleteraId(),
                            Map.of(
                                    "concepto", entrada.concepto(),
                                    "monto", entrada.monto().toPlainString(),
                                    "nivelDiligencia", nivel,
                                    "permitido", Boolean.toString(veredicto.permitido()),
                                    "motivoRechazo",
                                            veredicto.motivoRechazo() == null ? "" : veredicto.motivoRechazo()),
                            UUID.fromString(ctx.traza().id())));

            // AP-CU40-01 · denegar por omision.
            if (veredicto.sinLimiteConfigurado()) {
                throw new ErrorDeNegocio(CodigoError.de(40, 1), veredicto.motivoRechazo());
            }
            // AP-CU40-02 · el acumulado mas la operacion supera el tope. Se devuelve el
            // veredicto en vez de lanzar: quien llama necesita los disponibles para
            // decirselos al usuario.
            return veredicto;
        }));
    }

    public record EntradaLimite(UUID cuentaBilleteraId, String concepto, BigDecimal monto) {}
}
