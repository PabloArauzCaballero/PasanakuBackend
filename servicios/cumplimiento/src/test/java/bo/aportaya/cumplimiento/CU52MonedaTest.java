package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.aplicacion.CU52AtenderReclamo.EntradaReclamo;
import bo.aportaya.cumplimiento.aplicacion.ConsultarBandejaDeReclamos;
import bo.aportaya.cumplimiento.aplicacion.ConsultarBandejaDeReclamos.Fila;
import bo.aportaya.cumplimiento.infraestructura.BandejaDeReclamosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-52 · la moneda del monto reclamado (EJEC-7b, B-10, ambiguedad A-7, regla 91.1.2), contra la base real.
 *
 * <p>La entrada trae {@code moneda} OPCIONAL. Con monto y moneda se guarda la moneda en
 * {@code reclamo_cliente.moneda} y la bandeja la devuelve (USD, para que una moneda fija en el codigo falle). Un monto
 * sin moneda se acepta y queda con moneda NULL: no se supone BOB. Una moneda sin monto no califica nada y no se guarda.
 */
class CU52MonedaTest extends BaseDeCumplimiento {

    private static final String DESCRIPCION = "Me cobraron una comision en dolares que no reconozco.";

    private String punto;
    private ConsultarBandejaDeReclamos bandeja;

    @BeforeEach
    void escenario() {
        punto = "APP-" + UUID.randomUUID().toString().substring(0, 8);
        gobiernoFixtura.puntoDeReclamo(punto, "APP", true);
        bandeja =
                new ConsultarBandejaDeReclamos(new Datos(dsl), new BandejaDeReclamosRepositorio(), Reloj.delSistema());
    }

    private UUID ingresar(String monto, String moneda) {
        UUID usuario = fixtura.usuario();
        var ctx = ContextoSesion.de(
                usuario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
        return transaccion
                .execute(t -> reclamoCU.ingresar(
                        new EntradaReclamo(
                                usuario,
                                punto,
                                "COMISION",
                                "BILLETERA",
                                monto == null ? null : new BigDecimal(monto),
                                DESCRIPCION,
                                "APP",
                                moneda),
                        ctx))
                .reclamoId();
    }

    private Fila enLaFicha(UUID reclamo) {
        var operador = ContextoSesion.de(
                fixtura.usuario(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
        return transaccion
                .execute(t -> bandeja.ficha(reclamo, operador, "10.0.0.8"))
                .reclamo();
    }

    private String monedaGuardada(UUID reclamo) {
        return dslFixtura
                .fetchOne("SELECT moneda FROM cumplimiento.reclamo_cliente WHERE id = ?", reclamo)
                .get(0, String.class);
    }

    @Test
    @DisplayName(
            "Dado un reclamo que declara un monto en USD · Cuando se ingresa y se consulta en la bandeja · Entonces el reclamo guarda y devuelve el monto con su moneda USD")
    void montoConMoneda() {
        UUID reclamo = ingresar("18.00", "USD");

        assertThat(monedaGuardada(reclamo)).isEqualTo("USD");
        Fila fila = enLaFicha(reclamo);
        assertThat(fila.montoReclamado()).contains("18.00");
        assertThat(fila.moneda()).contains("USD");
    }

    @Test
    @DisplayName(
            "Dado un reclamo que declara un monto sin moneda · Cuando se ingresa · Entonces se acepta y el monto queda con moneda nula, sin suponer BOB")
    void montoSinMoneda() {
        UUID reclamo = ingresar("18.00", null);

        assertThat(monedaGuardada(reclamo)).isNull();
        Fila fila = enLaFicha(reclamo);
        assertThat(fila.montoReclamado()).contains("18.00");
        assertThat(fila.moneda()).isEmpty();
    }

    @Test
    @DisplayName(
            "Dado un reclamo que trae moneda pero ningún monto · Cuando se ingresa · Entonces se acepta sin monto y la moneda no se guarda")
    void monedaSinMonto() {
        UUID reclamo = ingresar(null, "USD");

        assertThat(monedaGuardada(reclamo)).isNull();
        Fila fila = enLaFicha(reclamo);
        assertThat(fila.montoReclamado()).isEmpty();
        assertThat(fila.moneda()).isEmpty();
    }
}
