package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.CU29DevolverFondo;
import bo.aportaya.garantia.aplicacion.CU29DevolverFondo.EntradaDevolucion;
import bo.aportaya.garantia.aplicacion.CU29DevolverFondo.SalidaDevolucion;
import bo.aportaya.garantia.aplicacion.CierreDelCicloDelFondo;
import bo.aportaya.garantia.aplicacion.FirmasDelReparto;
import bo.aportaya.garantia.aplicacion.RepartoDeRecargosSobrantes;
import bo.aportaya.garantia.dominio.puertos.AportadoPorParticipante;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Los recargos que sobran al cerrar un grupo se reparten segun lo aportado. Importes sinteticos. */
class CU29RecargosSobrantesTest extends BaseDeGarantia {

    private record Caso(UUID grupoId, UUID fondoId, UUID uno, UUID otro, ContextoSesion gestor) {}

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private Caso caso(String saldo) {
        var escenario = fixtura.escenario(fixtura.usuario());
        UUID fondo = fixtura.fondo(escenario.grupoId(), saldo);
        return new Caso(
                escenario.grupoId(),
                fondo,
                escenario.participanteId(),
                fixtura.otroParticipante(escenario.grupoId()),
                contextoDe(fixtura.usuario()));
    }

    private void movimiento(UUID fondoId, String tipo, String referenciaTipo, String monto) {
        dslFixtura.execute(
                """
                INSERT INTO garantia.movimiento_fondo
                    (id, fondo_id, tipo, monto, saldo_resultante, referencia_tipo, referencia_id,
                     descripcion, fecha, clave_idempotencia)
                VALUES (gen_random_uuid(), ?, ?, ?, 0, ?, gen_random_uuid(), 'Sintetico', now(),
                        'fixtura-' || gen_random_uuid())
                """,
                fondoId,
                tipo,
                new BigDecimal(monto),
                referenciaTipo);
    }

    private CU29DevolverFondo cu29(AportadoPorParticipante aportado, boolean encendido) {
        return new CU29DevolverFondo(
                new Datos(dsl),
                new FondoRepositorio(),
                new Outbox("garantia"),
                Reloj.delSistema(),
                titulares,
                new RepartoDeRecargosSobrantes(encendido, aportado));
    }

    private FirmasDelReparto firmas(AportadoPorParticipante aportado, boolean encendido) {
        return new FirmasDelReparto(
                new Datos(dsl),
                cu29(aportado, encendido),
                new RepartoDeRecargosSobrantes(encendido, aportado),
                Reloj.delSistema(),
                new org.springframework.beans.factory.support.StaticListableBeanFactory()
                        .getBeanProvider(CierreDelCicloDelFondo.class));
    }

    private SalidaDevolucion sistema(Caso c, AportadoPorParticipante aportado) {
        return transaccion.execute(
                t -> cu29(aportado, true).devolver(new EntradaDevolucion(c.grupoId(), true, 0), c.gestor()));
    }

    /** El sistema lo intenta y, si espera firmas, una persona prepara y otra autoriza. */
    private SalidaDevolucion devolver(Caso c, AportadoPorParticipante aportado) {
        var salida = sistema(c, aportado);
        if (!salida.enEsperaDeFirmas()) {
            return salida;
        }
        var prepara = contextoDe(fixtura.usuario());
        var autoriza = contextoDe(fixtura.usuario());
        transaccion.execute(t -> firmas(aportado, true).preparar(c.grupoId(), prepara));
        return transaccion.execute(t -> firmas(aportado, true).autorizar(c.grupoId(), autoriza));
    }

    private int devueltos(Caso c) {
        return contar("SELECT count(*)::int FROM garantia.devolucion_fondo WHERE fondo_id = ?", c.fondoId());
    }

    @Test
    @DisplayName(
            "Dado un grupo que terminó con recargos sobrantes y el reparto encendido · Cuando el sistema cierra el fondo y después una persona lo prepara y otra lo autoriza · Entonces no se reparte nada hasta la segunda firma y con ella cada uno recibe su parte una sola vez")
    void dosFirmas() {
        Caso c = caso("10.00");
        movimiento(c.fondoId(), "RECARGO_MORA", "TRANSACCION_BILLETERA", "10.00");
        AportadoPorParticipante uno = (g, m) -> Optional.of(Map.of(c.uno(), new BigDecimal("100.00")));

        assertThat(sistema(c, uno).enEsperaDeFirmas()).isTrue();
        transaccion.execute(t -> firmas(uno, true).preparar(c.grupoId(), contextoDe(fixtura.usuario())));
        assertThat(sistema(c, uno).enEsperaDeFirmas()).isTrue();
        assertThat(devueltos(c)).isZero();

        var autoriza = contextoDe(fixtura.usuario());
        transaccion.execute(t -> firmas(uno, true).autorizar(c.grupoId(), autoriza));
        assertThatThrownBy(() -> transaccion.execute(t -> firmas(uno, true).autorizar(c.grupoId(), autoriza)))
                .isInstanceOf(ErrorDeNegocio.class);
        assertThat(devueltos(c)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un reparto preparado · Cuando la misma persona intenta autorizarlo, o se escribe sin firmas en la base · Entonces no se mueve nada")
    void unaSolaPersonaNoAlcanza() {
        Caso c = caso("10.00");
        movimiento(c.fondoId(), "RECARGO_MORA", "TRANSACCION_BILLETERA", "10.00");
        AportadoPorParticipante uno = (g, m) -> Optional.of(Map.of(c.uno(), new BigDecimal("100.00")));
        sistema(c, uno);
        var persona = contextoDe(fixtura.usuario());
        transaccion.execute(t -> firmas(uno, true).preparar(c.grupoId(), persona));

        assertThatThrownBy(() -> transaccion.execute(t -> firmas(uno, true).autorizar(c.grupoId(), persona)))
                .isInstanceOf(ErrorDeNegocio.class);
        assertThatThrownBy(() -> transaccion.execute(t -> firmas(uno, false).preparar(c.grupoId(), persona)))
                .isInstanceOf(ErrorDeNegocio.class);
        assertThatThrownBy(
                        () -> dslFixtura.execute(
                                "UPDATE garantia.reparto_de_recargos SET autorizado_por = preparado_por, autorizado_en = now()"))
                .hasMessageContaining("ck_reparto_recargos_firmas");
        assertThatThrownBy(() -> dslFixtura.execute(
                        """
                        INSERT INTO garantia.devolucion_fondo (id, fondo_id, participante_id, monto_aportado,
                            monto_consumido, monto_a_devolver, monto_por_recargos, estado, fecha)
                        VALUES (gen_random_uuid(), ?, ?, 0, 0, 10, 10, 'CALCULADA', now())
                        """,
                        c.fondoId(),
                        c.uno()))
                .hasMessageContaining("R-GAR-33");
        assertThat(devueltos(c)).isZero();
    }

    @Test
    @DisplayName(
            "Dado un reparto preparado · Cuando el sobrante cambia antes de autorizarlo · Entonces no se mueve nada, queda anotada la cifra nueva sin firmas y se puede preparar de nuevo")
    void elImporteCambia() {
        Caso c = caso("15.00");
        movimiento(c.fondoId(), "RECARGO_MORA", "TRANSACCION_BILLETERA", "10.00");
        AportadoPorParticipante uno = (g, m) -> Optional.of(Map.of(c.uno(), new BigDecimal("100.00")));
        sistema(c, uno);
        transaccion.execute(t -> firmas(uno, true).preparar(c.grupoId(), contextoDe(fixtura.usuario())));
        movimiento(c.fondoId(), "RECARGO_MORA", "TRANSACCION_BILLETERA", "5.00");

        var salida = transaccion.execute(t -> firmas(uno, true).autorizar(c.grupoId(), contextoDe(fixtura.usuario())));

        assertThat(salida.enEsperaDeFirmas()).isTrue();
        assertThat(devueltos(c)).isZero();
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM garantia.reparto_de_recargos
                         WHERE fondo_id = ? AND monto = 15.00 AND preparado_por IS NULL AND autorizado_por IS NULL""",
                        c.fondoId()))
                .isEqualTo(1);
        assertThat(devolver(c, uno).devoluciones()).hasSize(1);
    }

    private BigDecimal leVuelve(Caso c, UUID participante) {
        return dslFixtura
                .fetchOne(
                        "SELECT monto_a_devolver FROM garantia.devolucion_fondo WHERE fondo_id = ? AND participante_id = ?",
                        c.fondoId(),
                        participante)
                .get(0, BigDecimal.class);
    }

    @Test
    @DisplayName(
            "Dado un fondo con aportes y recargos sobrantes y el reparto encendido · Cuando se cierra el grupo · Entonces cada uno recupera lo suyo y los recargos según lo que aportó")
    void segunLoAportado() {
        Caso c = caso("130.00");
        fixtura.aportarAlFondo(c.fondoId(), c.uno(), "60.00", "60.00");
        fixtura.aportarAlFondo(c.fondoId(), c.otro(), "40.00", "100.00");
        movimiento(c.fondoId(), "RECARGO_MORA", "TRANSACCION_BILLETERA", "30.00");

        var salida = devolver(
                c,
                (g, m) -> Optional.of(Map.of(c.uno(), new BigDecimal("300.00"), c.otro(), new BigDecimal("100.00"))));

        assertThat(salida.totalDevuelto()).isEqualByComparingTo(Dinero.de("130.00", Moneda.BOB));
        assertThat(leVuelve(c, c.uno())).isEqualByComparingTo("82.50");
        assertThat(leVuelve(c, c.otro())).isEqualByComparingTo("47.50");
    }

    @Test
    @DisplayName(
            "Dado un fondo con solo recargos que no se dividen exactos · Cuando se devuelve dos veces · Entonces el centavo que sobra queda asignado y la segunda vez no escribe nada")
    void residuoYRepeticion() {
        Caso c = caso("10.01");
        UUID tercero = fixtura.otroParticipante(c.grupoId());
        movimiento(c.fondoId(), "RECARGO_MORA", "TRANSACCION_BILLETERA", "10.01");
        AportadoPorParticipante iguales = (g, m) -> Optional.of(Map.of(
                c.uno(),
                new BigDecimal("100.00"),
                c.otro(),
                new BigDecimal("100.00"),
                tercero,
                new BigDecimal("100.00")));

        var salida = devolver(c, iguales);
        var repetida = devolver(c, iguales);

        assertThat(salida.devoluciones())
                .extracting(d -> d.aDevolver().monto().toPlainString())
                .containsExactlyInAnyOrder("3.34", "3.34", "3.33");
        assertThat(repetida.devoluciones()).isEmpty();
        assertThat(contar("SELECT count(*)::int FROM garantia.devolucion_fondo WHERE fondo_id = ?", c.fondoId()))
                .isEqualTo(3);
        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.fondo_garantia WHERE id = ? AND saldo_disponible = 0",
                        c.fondoId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un recargo reversado · Cuando se cierra el fondo · Entonces solo se reparten los recargos que siguen en pie")
    void elReversadoNoSeReparte() {
        Caso c = caso("20.00");
        movimiento(c.fondoId(), "RECARGO_MORA", "TRANSACCION_BILLETERA", "30.00");
        movimiento(c.fondoId(), "AJUSTE_CONTABLE", "REVERSO_TRANSACCION", "10.00");

        var salida = devolver(c, (g, m) -> Optional.of(Map.of(c.uno(), new BigDecimal("100.00"))));

        assertThat(salida.totalDevuelto()).isEqualByComparingTo(Dinero.de("20.00", Moneda.BOB));
    }

    @Test
    @DisplayName("rechaza repartir si aportes no contesta: no se devuelve nada")
    void sinSaberCuantoAportoCadaUno() {
        Caso c = caso("110.00");
        fixtura.aportarAlFondo(c.fondoId(), c.uno(), "100.00", "100.00");
        movimiento(c.fondoId(), "RECARGO_MORA", "TRANSACCION_BILLETERA", "10.00");

        assertThatThrownBy(() -> devolver(c, (g, m) -> Optional.empty())).isInstanceOf(ServicioNoDisponible.class);
        assertThat(contar("SELECT count(*)::int FROM garantia.devolucion_fondo WHERE fondo_id = ?", c.fondoId()))
                .isZero();
    }
}
