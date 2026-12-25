package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarMovimientosBilletera;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.LecturaDeSaldo;
import bo.aportaya.nucleofinanciero.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ExtractoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.MovimientoBilleteraRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.pruebas.IdsAleatorios;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

/**
 * D2 (Pablo, 2026-12-08) · cierra {@code campania-cu-principales} H5.S5.M1, contra PostgreSQL real: la billetera de
 * OTRA persona exige {@code BILLETERA_VER_TERCEROS}. Antes bastaba una sesion de operador (la politica de fila deja
 * pasar al rol privilegiado): el permiso de terceros no se miraba. Datos sinteticos.
 *
 * <p>Doble declarado: {@code HechosDeOtrosServicios} (lo que {@code aportes} dice comprometido) es un mock que
 * responde «sin dato»; no se verifica contra el servicio real de {@code aportes}.
 */
class CU13BilleteraAjenaTest extends BaseDeBilletera {

    private static ConsultarSaldo saldos;
    private static ConsultarMovimientosBilletera movimientos;

    @BeforeAll
    static void armar() {
        var datos = new Datos(dsl);
        var cuentas = new CuentaBilleteraRepositorio();
        var hechos = Mockito.mock(HechosDeOtrosServicios.class);
        Mockito.when(hechos.comprometidoEnPozos(Mockito.any(), Mockito.any())).thenReturn(Optional.empty());
        saldos = new ConsultarSaldo(
                new LecturaDeSaldo(datos, cuentas, new ExtractoRepositorio(), Reloj.delSistema()), hechos);
        movimientos = new ConsultarMovimientosBilletera(
                datos,
                cuentas,
                new MovimientoBilleteraRepositorio(),
                new ExtractoRepositorio(),
                Reloj.delSistema(),
                50);
    }

    private static String codigo(Throwable e) {
        return ((ErrorDeNegocio) e).codigo().valor();
    }

    @Test
    @DisplayName("rls: correcto: la persona ve el saldo y los movimientos de su propia cuenta, sin permiso de terceros")
    void laPropiaSeVe() {
        UUID ana = fixtura.usuario();
        UUID cuenta = fixtura.billetera(ana, "ESTANDAR", new BigDecimal("10.00"));

        var saldo = transaccion.execute(t -> saldos.ejecutar(cuenta, contextoDe(ana), false));
        var lista = transaccion.execute(t -> movimientos.ejecutar(cuenta, 5, contextoDe(ana), false));

        assertThat(saldo.cuentaId()).isEqualTo(cuenta);
        assertThat(lista.cuentaId()).isEqualTo(cuenta);
    }

    @Test
    @DisplayName("rls: limite: un operador CON BILLETERA_VER_TERCEROS ve la cuenta de otra persona")
    void elDelegadoVeLaAjena() {
        UUID ana = fixtura.usuario();
        UUID cuenta = fixtura.billetera(ana, "ESTANDAR", new BigDecimal("10.00"));
        UUID operador = fixtura.usuario();

        var saldo = transaccion.execute(t -> saldos.ejecutar(cuenta, operadorDe(operador), true, "10.0.0.9"));
        var lista = transaccion.execute(t -> movimientos.ejecutar(cuenta, 5, operadorDe(operador), true, "10.0.0.9"));

        assertThat(saldo.cuentaId()).isEqualTo(cuenta);
        assertThat(lista.cuentaId()).isEqualTo(cuenta);
    }

    @Test
    @DisplayName(
            "rls: invalido: un operador SIN BILLETERA_VER_TERCEROS recibe AP-CU13-01 aunque la politica de fila lo deje pasar")
    void elOperadorSinElPermisoNoVeLaAjena() {
        UUID ana = fixtura.usuario();
        UUID cuenta = fixtura.billetera(ana, "ESTANDAR", new BigDecimal("10.00"));
        UUID operador = fixtura.usuario();

        assertThatThrownBy(() -> transaccion.execute(t -> saldos.ejecutar(cuenta, operadorDe(operador), false)))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU13-01"));
        assertThatThrownBy(() -> transaccion.execute(t -> movimientos.ejecutar(cuenta, 5, operadorDe(operador), false)))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU13-01"));
    }

    @Test
    @DisplayName(
            "rls: invalido: otra persona (participante) con o sin el flag tampoco ve la cuenta de Ana: la politica de fila la oculta")
    void otroParticipanteNoLaVe() {
        UUID ana = fixtura.usuario();
        UUID cuenta = fixtura.billetera(ana, "ESTANDAR", new BigDecimal("10.00"));
        UUID beto = fixtura.usuario();

        assertThatThrownBy(() -> transaccion.execute(t -> saldos.ejecutar(cuenta, contextoDe(beto), false)))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU13-01"));
        assertThatThrownBy(() -> transaccion.execute(t -> movimientos.ejecutar(cuenta, 5, contextoDe(beto), false)))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU13-01"));
    }

    private int lecturasAjenas(UUID consultor, UUID afectado) {
        return ((Number) dsl.fetchValue(
                        """
                        SELECT count(*) FROM comun.registro_acceso_datos
                         WHERE usuario_consultor_id = ? AND usuario_afectado_id = ?
                           AND tipo_dato = 'HISTORIAL_PAGOS' AND operacion = 'LECTURA'
                        """,
                        consultor,
                        afectado))
                .intValue();
    }

    @Test
    @DisplayName(
            "rls: D9 correcto: la lectura de saldo y de movimientos de OTRA persona deja un rastro por lectura, con el origen y sin importes; la propia no deja ninguno")
    void laLecturaAjenaDejaRastro() {
        UUID ana = fixtura.usuario();
        UUID cuenta = fixtura.billetera(ana, "ESTANDAR", new BigDecimal("10.00"));
        UUID operador = fixtura.usuario();

        transaccion.execute(t -> saldos.ejecutar(cuenta, contextoDe(ana), false, "10.0.0.1"));
        transaccion.execute(t -> movimientos.ejecutar(cuenta, 5, contextoDe(ana), false, "10.0.0.1"));
        assertThat(lecturasAjenas(ana, ana)).isZero();

        transaccion.execute(t -> saldos.ejecutar(cuenta, operadorDe(operador), true, "10.0.0.9"));
        assertThat(lecturasAjenas(operador, ana)).isEqualTo(1);
        transaccion.execute(t -> movimientos.ejecutar(cuenta, 5, operadorDe(operador), true, "10.0.0.9"));
        assertThat(lecturasAjenas(operador, ana)).isEqualTo(2);

        String filas = (String) dsl.fetchValue(
                """
                SELECT string_agg(row_to_json(r)::text, ' ') FROM comun.registro_acceso_datos r
                 WHERE usuario_consultor_id = ? AND usuario_afectado_id = ?
                """,
                operador,
                ana);
        assertThat(filas).contains("10.0.0.9").contains("CU-13");
        // Fuera de los UUID y de la hora: una lectura en el segundo 10,00 traia "10.00" sin que hubiera importe.
        assertThat(IdsAleatorios.sinIdsNiInstantes(filas)).doesNotContain("10.00");
    }

    @Test
    @DisplayName(
            "rls: D9 limite: una lectura ajena sin origen de la peticion no se sirve y no deja fila (sin rastro no se lee)")
    void sinOrigenNoSeLee() {
        UUID ana = fixtura.usuario();
        UUID cuenta = fixtura.billetera(ana, "ESTANDAR", new BigDecimal("10.00"));
        UUID operador = fixtura.usuario();

        assertThatThrownBy(() -> transaccion.execute(t -> saldos.ejecutar(cuenta, operadorDe(operador), true, null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() ->
                        transaccion.execute(t -> movimientos.ejecutar(cuenta, 5, operadorDe(operador), true, " ")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(lecturasAjenas(operador, ana)).isZero();
    }

    @Test
    @DisplayName(
            "rls: D9 invalido: la lectura ajena rechazada (sin permiso, o cuenta inexistente) no deja rastro de una lectura que no ocurrio")
    void laLecturaRechazadaNoDejaRastro() {
        UUID ana = fixtura.usuario();
        UUID cuenta = fixtura.billetera(ana, "ESTANDAR", new BigDecimal("10.00"));
        UUID operador = fixtura.usuario();

        assertThatThrownBy(() ->
                        transaccion.execute(t -> saldos.ejecutar(cuenta, operadorDe(operador), false, "10.0.0.9")))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU13-01"));
        assertThatThrownBy(() -> transaccion.execute(
                        t -> movimientos.ejecutar(UUID.randomUUID(), 5, operadorDe(operador), true, "10.0.0.9")))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU13-01"));
        assertThat(lecturasAjenas(operador, ana)).isZero();
    }
}
