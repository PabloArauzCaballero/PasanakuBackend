package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.CU19ReembolsarPago.EntradaReembolso;
import bo.aportaya.aportes.aplicacion.CU21CobrarAporte.EntradaCobro;
import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDelPeriodo;
import bo.aportaya.aportes.aplicacion.LecturaDelRecaudoDelPeriodo;
import bo.aportaya.aportes.infraestructura.RecaudoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * EJEC-20b · R20-06: el reembolso de CU-19 devuelve la cuota a pendiente y, con eso, el recaudo que {@code aportes}
 * informa a {@code entregas} ({@code GET /aportes/periodos/{id}/recaudo}, la MISMA consulta) vuelve a tener faltante. Es
 * lo que CU-28 relee antes de emitir (R20-01): por eso el reembolso posterior al fondeo frena el desembolso sin evento
 * compensatorio.
 */
class CU19RecaudoTrasReembolsoTest extends BaseDeAportes {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    @Test
    @DisplayName(
            "Dado un período recaudado completo con un pago de Bs 500 · Cuando se ejecuta un reembolso aprobado de ese pago · Entonces el recaudo que consulta entregas vuelve a informar faltante de Bs 500")
    void reembolsoBajaElRecaudo() {
        UUID usuario = fixtura.usuario();
        var obligacion = fixtura.obligacion(usuario, "500.00", 10);
        ContextoSesion ctx = contextoDe(usuario);
        var cobro = transaccion.execute(t -> cobroCU.acreditar(
                new EntradaCobro(
                        "cob-" + UUID.randomUUID(),
                        obligacion.id(),
                        bob("500.00"),
                        bob("0.00"),
                        "BILLETERA_MOVIL",
                        "ref",
                        Optional.empty(),
                        true),
                ctx));
        UUID periodo = dsl.fetchOne("SELECT periodo_id FROM aportes.obligacion_aporte WHERE id = ?", obligacion.id())
                .get(0, UUID.class);
        var consulta = new ConsultarRecaudoDelPeriodo(
                new LecturaDelRecaudoDelPeriodo(new Datos(dsl), new RecaudoRepositorio()),
                MayorSinTope.DOBLE,
                Reloj.delSistema());

        var antes = transaccion.execute(t -> consulta.ejecutar(periodo, ctx));
        assertThat(antes.recaudo().faltante())
                .as("antes del reembolso el periodo esta recaudado")
                .isEqualTo(bob("0.00"));

        ContextoSesion soporte = contextoDe(fixtura.usuario());
        var solicitud = transaccion.execute(t -> reembolsoCU.solicitar(
                new EntradaReembolso(cobro.pagoId(), bob("500.00"), "DUPLICADO", "reemb-" + UUID.randomUUID()),
                soporte));
        transaccion.execute(t -> reembolsoCU.aprobar(solicitud.reembolsoId(), contextoDe(fixtura.usuario())));

        var despues = transaccion.execute(t -> consulta.ejecutar(periodo, ctx));
        assertThat(despues.recaudo().confirmado()).isEqualTo(bob("0.00"));
        assertThat(despues.recaudo().faltante()).isEqualTo(bob("500.00"));
    }
}
