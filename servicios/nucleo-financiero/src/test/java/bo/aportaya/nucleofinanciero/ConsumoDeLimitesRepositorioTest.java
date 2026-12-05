package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.CU40EvaluarLimites.EntradaLimites;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarConsumoDeLimites;
import bo.aportaya.nucleofinanciero.infraestructura.ConsumoDeLimitesRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H4.S5.M2 · la lectura de servicio del consumo de limites contra PostgreSQL real (politica de fila incluida). El
 * consumo se escribe por el camino real —el CU-40 de este servicio al aplicar una operacion— y se lee con la
 * identidad {@code SERVICIO_CUMPLIMIENTO}, como lo hara {@code cumplimiento}. Tres niveles: correcto, limite e
 * invalido.
 */
class ConsumoDeLimitesRepositorioTest extends BaseDeBilletera {

    private static final String RETIRO = "RETIRO";
    private static final String ESTANDAR = "ESTANDAR";

    private final ConsultarConsumoDeLimites consulta = new ConsultarConsumoDeLimites(
            new Datos(dsl), new CuentaBilleteraRepositorio(), new ConsumoDeLimitesRepositorio(), Reloj.delSistema());

    @AfterEach
    void limpiar() {
        fixtura.limpiarBilleteras();
    }

    private static ContextoSesion servicio() {
        return ContextoSesion.de(
                UUID.randomUUID(),
                "SERVICIO_CUMPLIMIENTO",
                new Traza(UUID.randomUUID().toString()));
    }

    private Optional<ConsultarConsumoDeLimites.Salida> leer(UUID cuenta, ContextoSesion ctx) {
        return transaccion.execute(t -> consulta.ejecutar(cuenta, ctx));
    }

    @Test
    @DisplayName("correcto: lo que el CU-40 acumulo al aplicar es lo que lee el servicio, con moneda y nivel")
    void loAcumuladoEsLoLeido() {
        UUID usuario = fixtura.usuario();
        UUID cuenta = fixtura.billetera(usuario, ESTANDAR, new BigDecimal("5000.00"));
        UUID limite = fixtura.limite(RETIRO, ESTANDAR, "MES", new BigDecimal("1000.00"), null);
        ContextoSesion titular = contextoDe(usuario);
        Dinero novecientos = Dinero.de("900.00", Moneda.BOB);
        transaccion.execute(e -> {
            var aplicados = limitesCU.exigirDentroDe(dsl, new EntradaLimites(cuenta, RETIRO, novecientos), titular);
            limitesCU.acumularDentroDe(dsl, cuenta, aplicados, novecientos);
            return null;
        });

        var salida = leer(cuenta, servicio()).orElseThrow();

        assertThat(salida.cuentaId()).isEqualTo(cuenta);
        assertThat(salida.nivelDebidaDiligencia()).isEqualTo(ESTANDAR);
        assertThat(salida.consumos()).singleElement().satisfies(c -> {
            assertThat(c.limiteId()).isEqualTo(limite);
            assertThat(c.montoAcumulado()).isEqualTo(novecientos);
            assertThat(c.cantidadAcumulada()).isEqualTo(1);
            assertThat(c.ventanaInicio()).isBefore(salida.alCorteDe());
            assertThat(c.ventanaFin()).isAfter(salida.alCorteDe());
        });
    }

    @Test
    @DisplayName("limite: sin consumo la lista va vacia, y una ventana ya cerrada no cuenta")
    void sinConsumoYVentanaVencida() {
        UUID usuario = fixtura.usuario();
        UUID cuenta = fixtura.billetera(usuario, ESTANDAR, new BigDecimal("100.00"));
        UUID limite = fixtura.limite(RETIRO, ESTANDAR, "MES", new BigDecimal("1000.00"), null);

        assertThat(leer(cuenta, servicio()).orElseThrow().consumos()).isEmpty();

        // El mes pasado consumio 999: esa ventana ya cerro y no le come el cupo de este mes.
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.consumo_limite
                    (cuenta_billetera_id, limite_id, ventana_inicio, ventana_fin,
                     monto_acumulado, cantidad_acumulada, actualizado_en)
                VALUES (?, ?, date_trunc('month', now()) - interval '1 month', date_trunc('month', now()),
                        999.00, 3, now())
                """,
                cuenta,
                limite);

        assertThat(leer(cuenta, servicio()).orElseThrow().consumos()).isEmpty();
    }

    @Test
    @DisplayName("invalido: cuenta inexistente da vacio (404); un titular o la cuenta de otro servicio no leen")
    void invalidos() {
        assertThat(leer(UUID.randomUUID(), servicio())).isEmpty();

        UUID usuario = fixtura.usuario();
        UUID cuenta = fixtura.billetera(usuario, ESTANDAR, new BigDecimal("100.00"));
        // El titular de la cuenta no es el servicio: aunque la ruta lo deje pasar por error, el caso de uso frena.
        assertThatThrownBy(() -> leer(cuenta, contextoDe(usuario)))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("SERVICIO_CUMPLIMIENTO");
        assertThatThrownBy(() -> leer(
                        cuenta,
                        ContextoSesion.de(
                                UUID.randomUUID(),
                                "SERVICIO_ENTREGAS",
                                new Traza(UUID.randomUUID().toString()))))
                .isInstanceOf(ErrorDeNegocio.class);
    }
}
