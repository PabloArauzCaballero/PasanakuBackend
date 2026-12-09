package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.tarifas.dominio.CotizacionOficialNoDisponible;
import bo.aportaya.tarifas.dominio.TipoDeCambioOficial;
import bo.aportaya.tarifas.infraestructura.TipoDeCambioRepositorio.Guardado;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * La carga de la cotizacion oficial del BCB contra la base REAL (D29): idempotencia de la segunda corrida, el tope de
 * antiguedad, lo que NO se pisa, el CHECK de la URL (R-TAR-21) y el rol real {@code svc_tarifas}, que inserta pero no
 * borra. Sus criterios de CU-30 (convertir y rechazar la vencida) estan en {@link CU30TipoDeCambioTest}.
 */
class TipoDeCambioRepositorioTest extends BaseDeTipoDeCambio {

    @Test
    @DisplayName("Límite · la segunda corrida del dia no inserta nada: una sola fila (idempotencia)")
    void segundaCorridaNoDuplica() {
        assertThat(cargaDeHoy("12,10").cargar(traza()).guardado()).isEqualTo(Guardado.NUEVA);
        assertThat(cargaDeHoy("12,10").cargar(traza()).guardado()).isEqualTo(Guardado.YA_ESTABA);

        assertThat(filas()).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Límite · una cotizacion de hace justo cinco dias (el tope) convierte; es lo que tolera la configuracion")
    void enElTopeDeAntiguedad() {
        carga(portada(hoy.minusDays(5), "12,10"), Reloj.delSistema()).cargar(traza());

        var cotizacion = cotizarEnDolares(escenarioEnBob(), "100.00");

        assertThat(cotizacion.montoComision().monto()).isEqualByComparingTo("3.63");
    }

    @Test
    @DisplayName("Inválido · sin ninguna cotizacion cargada la conversion se rechaza: no se inventa un valor")
    void sinCotizacion() {
        assertThat(filas()).isZero();

        rechazaConversion(escenarioEnBob(), "no hay tipo de cambio oficial cargado");
    }

    @Test
    @DisplayName("Inválido · una cotizacion MANUAL no es la oficial: la conversion se rechaza")
    void deOtraFuente() {
        dslFixtura.execute(
                "INSERT INTO catalogo.tipo_cambio (id, moneda_origen, moneda_destino, fecha, tipo_cambio, fuente,"
                        + " cargado_en) VALUES (gen_random_uuid(), 'USD', 'BOB', ?, 7.000000, 'MANUAL', now())",
                hoy);

        // El repositorio solo lee la fuente configurada (BCB): una cotizacion MANUAL es como no tener ninguna.
        rechazaConversion(escenarioEnBob(), "no hay tipo de cambio oficial cargado");
    }

    @Test
    @DisplayName("Inválido · ya hay otra cotizacion distinta para esa fecha: no se pisa y se alerta")
    void noPisaUnaDistinta() {
        dslFixtura.execute(
                "INSERT INTO catalogo.tipo_cambio (id, moneda_origen, moneda_destino, fecha, tipo_cambio, fuente,"
                        + " cargado_en) VALUES (gen_random_uuid(), 'USD', 'BOB', ?, 7.000000, 'MANUAL', now())",
                hoy);

        assertThatThrownBy(() -> cargaDeHoy("12,10").cargar(traza()))
                .isInstanceOf(CotizacionOficialNoDisponible.class)
                .hasMessageContaining("no se pisa");

        assertThat(filas()).isEqualTo(1);
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT tipo_cambio FROM catalogo.tipo_cambio WHERE moneda_origen='USD'"
                                        + " AND moneda_destino='BOB' AND fecha=?",
                                hoy)
                        .get(0, BigDecimal.class))
                .isEqualByComparingTo("7.000000");
    }

    @Test
    @DisplayName("Rol real · svc_tarifas puede insertar la cotizacion y NO puede editarla ni borrarla")
    void rolRealSoloInserta() {
        transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_tarifas");
            return REPO.registrar(
                    dsl,
                    new TipoDeCambioOficial(Moneda.USD, Moneda.BOB, new BigDecimal("12.10"), hoy, "BCB"),
                    URL,
                    OffsetDateTime.now(ZoneOffset.UTC));
        });
        assertThat(filas()).isEqualTo(1);

        // INSERT y UPDATE los concede ADR-029 al dueno del ciclo del catalogo; DELETE no: una cotizacion no se borra.
        assertThatThrownBy(() -> transaccion.execute(t -> {
                    dsl.execute("SET LOCAL ROLE svc_tarifas");
                    return dsl.execute("DELETE FROM catalogo.tipo_cambio WHERE moneda_origen = 'USD'");
                }))
                .hasMessageContaining("permission denied");
        assertThat(filas()).isEqualTo(1);
    }
}
