package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.CU29DevolverFondo;
import bo.aportaya.garantia.aplicacion.CU29DevolverFondo.EntradaDevolucion;
import bo.aportaya.garantia.aplicacion.CU29DevolverFondo.SalidaDevolucion;
import bo.aportaya.garantia.aplicacion.RepartoDeRecargosSobrantes;
import bo.aportaya.garantia.dominio.puertos.AportadoPorParticipante;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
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

    private SalidaDevolucion devolver(Caso c, AportadoPorParticipante aportado) {
        var cu = new CU29DevolverFondo(
                new Datos(dsl),
                new FondoRepositorio(),
                new Outbox("garantia"),
                Reloj.delSistema(),
                titulares,
                new RepartoDeRecargosSobrantes(true, aportado));
        return transaccion.execute(t -> cu.devolver(new EntradaDevolucion(c.grupoId(), true, 0), c.gestor()));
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
    @DisplayName("correcto: cada uno recupera lo suyo del fondo y los recargos segun lo que aporto al grupo")
    void segunLoAportado() {
        Caso c = caso("130.00");
        fixtura.aportarAlFondo(c.fondoId(), c.uno(), "60.00", "60.00");
        fixtura.aportarAlFondo(c.fondoId(), c.otro(), "40.00", "100.00");
        movimiento(c.fondoId(), "RECARGO_MORA", "TRANSACCION_BILLETERA", "30.00");

        var salida = devolver(
                c,
                (g, m) -> Optional.of(
                        Map.of(c.uno(), new BigDecimal("300.00"), c.otro(), new BigDecimal("100.00"))));

        assertThat(salida.totalDevuelto()).isEqualByComparingTo(Dinero.de("130.00", Moneda.BOB));
        assertThat(leVuelve(c, c.uno())).isEqualByComparingTo("82.50");
        assertThat(leVuelve(c, c.otro())).isEqualByComparingTo("47.50");
    }

    @Test
    @DisplayName("limite: un fondo con solo recargos asigna el centavo que sobra; repetirlo no escribe nada")
    void residuoYRepeticion() {
        Caso c = caso("10.01");
        UUID tercero = fixtura.otroParticipante(c.grupoId());
        movimiento(c.fondoId(), "RECARGO_MORA", "TRANSACCION_BILLETERA", "10.01");
        AportadoPorParticipante iguales = (g, m) -> Optional.of(Map.of(
                c.uno(), new BigDecimal("100.00"),
                c.otro(), new BigDecimal("100.00"),
                tercero, new BigDecimal("100.00")));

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
    @DisplayName("un recargo reversado no se reparte: solo los que siguen en pie")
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
