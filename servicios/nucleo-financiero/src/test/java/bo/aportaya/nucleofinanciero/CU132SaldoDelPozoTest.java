package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarSaldoDelPozo;
import bo.aportaya.nucleofinanciero.infraestructura.SaldoDelPozoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S1.M5 · el saldo del pozo sale del MAYOR, contra PostgreSQL real. Tres niveles: correcto (un cobro por billetera y otro por
 * QR suman; coincide con la cuenta del plan), limite (grupo sin asientos = 0.00; la reversa lo devuelve a cero; un grupo ajeno
 * no se mezcla), invalido (una identidad que no es SERVICIO_APORTES se rechaza; USD sin cuenta del plan, AP-CU24-02).
 */
class CU132SaldoDelPozoTest extends BaseDeAportes {

    private ConsultarSaldoDelPozo consulta() {
        return new ConsultarSaldoDelPozo(
                new Datos(dsl),
                new SaldoDelPozoRepositorio(),
                (logica, moneda) -> Optional.ofNullable(MAPEO.get(logica + "." + moneda.name())));
    }

    private ContextoSesion servicio() {
        return ContextoSesion.deSistema(UUID.randomUUID(), new bo.aportaya.plataforma.dominio.Traza("t-132"));
    }

    private ContextoSesion como(String rol) {
        return new ContextoSesion(UUID.randomUUID(), rol, new bo.aportaya.plataforma.dominio.Traza("t-132"), null);
    }

    @Test
    @DisplayName(
            "correcto: un cobro por billetera (500) y otro por QR (300) dejan un pozo de 800.00 en el mayor, igual a la"
                    + " cuenta del plan; un grupo sin asientos tiene 0.00 y otro grupo no se mezcla")
    void elPozoEsLoQueDiceElMayor() {
        var a = aporte("1000.00");
        var otro = aporte("1000.00");
        assertThat(transaccion
                        .execute(t -> consulta().de(a.grupo(), Moneda.BOB, servicio()))
                        .esCero())
                .isTrue();

        procesar(cobrado(a, "500.00"));
        procesar(cobrado(a, "300.00", "BOB", "QR_INTEROPERABLE"));
        procesar(cobrado(otro, "200.00"));

        var saldo = transaccion.execute(t -> consulta().de(a.grupo(), Moneda.BOB, servicio()));
        assertThat(saldo.monto()).isEqualByComparingTo("800.00");
        assertThat(saldo.moneda()).isEqualTo(Moneda.BOB);
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo(saldo.monto());
        assertThat(transaccion
                        .execute(t -> consulta().de(otro.grupo(), Moneda.BOB, servicio()))
                        .monto())
                .isEqualByComparingTo("200.00");
        System.out.println("CUADRE | saldo del pozo segun el mayor " + saldo.monto()
                + " | libro de la billetera del grupo " + saldoDelLibro(a.billeteraDelGrupo()));
    }

    @Test
    @DisplayName("limite: la reversa del aporte (contra-asiento) devuelve el pozo a cero")
    void laReversaLoDevuelveACero() {
        var a = aporte("1000.00");
        var salida = procesar(cobrado(a, "500.00"));
        assertThat(transaccion
                        .execute(t -> consulta().de(a.grupo(), Moneda.BOB, servicio()))
                        .monto())
                .isEqualByComparingTo("500.00");

        Reversos.pedirYAutorizar(
                transaccion,
                reversoCU,
                new bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.EntradaReverso(
                        "rev-pozo-" + UUID.randomUUID(),
                        salida.transaccionId().orElseThrow(),
                        "ANULACION",
                        "Reversa del aporte para medir el saldo del pozo"),
                contextoDe(fixtura.usuario()),
                fixtura.usuario());

        assertThat(transaccion
                        .execute(t -> consulta().de(a.grupo(), Moneda.BOB, servicio()))
                        .esCero())
                .isTrue();
    }

    @Test
    @DisplayName(
            "invalido: un rol que no es SERVICIO_APORTES se rechaza (AP-CU132-01); USD sin cuenta del plan, AP-CU24-02")
    void rechazos() {
        var a = aporte("0.00");
        for (String rol : new String[] {"PARTICIPANTE", "SERVICIO_ERP", "SERVICIO_TRANSPARENCIA"}) {
            assertThatThrownBy(() -> transaccion.execute(t -> consulta().de(a.grupo(), Moneda.BOB, como(rol))))
                    .isInstanceOf(ErrorDeNegocio.class)
                    .satisfies(x -> assertThat(codigo(x)).isEqualTo("AP-CU132-01"));
        }
        // La identidad de servicio correcta pasa (como lo deja IdentidadDeServicio.como en la ruta).
        assertThat(transaccion
                        .execute(t -> consulta().de(a.grupo(), Moneda.BOB, como("SERVICIO_APORTES")))
                        .esCero())
                .isTrue();
        assertThatThrownBy(() -> transaccion.execute(t -> consulta().de(a.grupo(), Moneda.USD, servicio())))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(x -> assertThat(codigo(x)).isEqualTo("AP-CU24-02"));
    }
}
