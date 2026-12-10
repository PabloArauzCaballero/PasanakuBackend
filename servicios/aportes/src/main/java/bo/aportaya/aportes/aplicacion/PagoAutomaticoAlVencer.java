package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.PagoAutomaticoRepositorio;
import bo.aportaya.aportes.infraestructura.PagoAutomaticoRepositorio.CuotaPorPagar;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * H3.S1.M4 · el pago automatico: al vencer la cuota, quien lo pidio la paga con el saldo de su billetera.
 *
 * <p>Decision de producto, supuesto <b>a confirmar con Pablo</b> (la fila esperaba la decision y se tomo la recomendada):
 * se dispara <b>al vencer</b> (no antes) y solo mientras la cuota siga dentro de la gracia; no se reintenta mas alla. Cada
 * dia es un intento nuevo con su clave ({@code auto:<fecha>} sobre la obligacion): el mismo dia dos corridas pagan una vez.
 *
 * <p>Si el saldo no alcanza NO se cobra: el pago se registra por {@link CU21PagarConSaldo} (el camino de siempre) y
 * {@code nucleo-financiero} lo rechaza por saldo ({@code AP-CU12-01}, sin mover un centavo), con lo que
 * {@code aportes} compensa el pago y la cuota queda pendiente (saga {@code aporte_no_aplicado}, ya existente y probada). El
 * saldo nunca queda negativo. Cada cuota va en su propia transaccion: una que falla no frena a las demas.
 */
@Service
public class PagoAutomaticoAlVencer {

    private static final Logger LOG = LoggerFactory.getLogger(PagoAutomaticoAlVencer.class);
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000a42");

    public record Resultado(int intentadas, int pagadas, int fallidas) {}

    private final Datos datos;
    private final TransactionTemplate lectura;
    private final TransactionTemplate escritura;
    private final PagoAutomaticoRepositorio preferencias;
    private final CU21PagarConSaldo conSaldo;
    private final Reloj reloj;

    public PagoAutomaticoAlVencer(
            Datos datos,
            org.springframework.transaction.PlatformTransactionManager transacciones,
            PagoAutomaticoRepositorio preferencias,
            CU21PagarConSaldo conSaldo,
            Reloj reloj) {
        this.datos = datos;
        this.lectura = new TransactionTemplate(transacciones);
        this.lectura.setReadOnly(true);
        // Cada cuota en SU transaccion: una que falla se revierte sola y no arrastra a las demas.
        this.escritura = new TransactionTemplate(transacciones);
        this.preferencias = preferencias;
        this.conSaldo = conSaldo;
        this.reloj = reloj;
    }

    public Resultado correr() {
        LocalDate hoy = reloj.hoy();
        var sistema =
                ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
        var cuotas = lectura.execute(t -> datos.conContexto(sistema, dsl -> preferencias.cuotasDeHoy(dsl, hoy)));
        int pagadas = 0;
        int fallidas = 0;
        for (CuotaPorPagar cuota : cuotas) {
            try {
                var ctx = ContextoSesion.de(
                        cuota.usuarioId(),
                        "PARTICIPANTE",
                        new Traza(UUID.randomUUID().toString()));
                // La clave es por obligacion (la unicidad es obligacion + clave) y corta: la referencia del saldo
                // arrastra obligacion y clave (<= 80).
                var clave = "auto:" + hoy;
                var salida = escritura.execute(
                        t -> conSaldo.pagarConSaldo(clave, cuota.obligacionId(), Optional.empty(), true, ctx));
                if (salida != null && salida.esNuevo()) {
                    pagadas++;
                }
            } catch (RuntimeException noSePudo) {
                fallidas++;
                // Solo identificadores y la clase del fallo: nunca importes ni datos de personas (regla 90.2.1).
                LOG.warn(
                        "pago automatico: la cuota {} no se pago hoy ({})",
                        cuota.obligacionId(),
                        noSePudo.getClass().getSimpleName());
            }
        }
        return new Resultado(cuotas.size(), pagadas, fallidas);
    }
}
