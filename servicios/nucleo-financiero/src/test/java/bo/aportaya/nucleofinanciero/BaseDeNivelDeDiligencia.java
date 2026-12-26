package bo.aportaya.nucleofinanciero;

import bo.aportaya.nucleofinanciero.aplicacion.AplicarNivelDeDiligencia;
import bo.aportaya.nucleofinanciero.aplicacion.AplicarNivelDeDiligencia.DiligenciaElevada;
import bo.aportaya.nucleofinanciero.aplicacion.AplicarNivelDeDiligencia.Resultado;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

/** Una persona recien verificada: billetera SIMPLIFICADA. Topes sinteticos de recarga, distintos por nivel. */
abstract class BaseDeNivelDeDiligencia extends BaseConRolReal {

    static final OffsetDateTime LUNES = OffsetDateTime.parse("2026-12-21T12:00:00Z");
    static final OffsetDateTime MARTES = LUNES.plusDays(1);

    @Autowired
    AplicarNivelDeDiligencia niveles;

    UUID ana;
    UUID deAna;

    @BeforeEach
    void recienVerificada() {
        fixtura.tipoDeCambioDeHoy();
        tope("SIMPLIFICADA", "100.00", "300.00");
        tope("ESTANDAR", "500.00", "1000.00");
        tope("REFORZADA", "200.00", "600.00");
        ana = fixtura.usuario();
        deAna = fixtura.billetera(ana, "SIMPLIFICADA", BigDecimal.ZERO);
    }

    private void tope(String nivel, String porOperacion, String porMes) {
        fixtura.limite("RECARGA", nivel, "OPERACION", new BigDecimal(porOperacion), null);
        fixtura.limite("RECARGA", nivel, "MES", new BigDecimal(porMes), null);
    }

    static DiligenciaElevada aprobada(UUID usuario, String nivel, OffsetDateTime cuando) {
        return new DiligenciaElevada(UUID.randomUUID(), UUID.randomUUID(), usuario, nivel, cuando);
    }

    Resultado aplicar(String nivel, OffsetDateTime cuando) {
        return niveles.aplicar(aprobada(ana, nivel, cuando));
    }

    /** Pide y paga una recarga por HTTP; devuelve el codigo del pedido. */
    int recargar(String monto) {
        var pedida = enviar(
                ana,
                "/billetera/recargas",
                UUID.randomUUID(),
                """
                {"cuentaBilleteraId":"%s","monto":{"monto":"%s","moneda":"BOB"},"medio":"QR"}"""
                        .formatted(deAna, monto));
        if (pedida.estado() == 201) {
            var pago = enviar(
                    ana,
                    "/recargas-de-prueba/"
                            + pedida.json().path("ordenRecargaId").asText() + "/pago",
                    UUID.randomUUID(),
                    "{}");
            org.assertj.core.api.Assertions.assertThat(pago.estado())
                    .as(pago.crudo())
                    .isEqualTo(200);
        }
        return pedida.estado();
    }

    String nivelDe(UUID cuenta) {
        return dslFixtura
                .fetchOne("SELECT nivel_debida_diligencia FROM nucleo_financiero.cuenta_billetera WHERE id = ?", cuenta)
                .get(0, String.class);
    }

    /** Los cambios anotados, en orden y con la marca de R-AUD-18: «SIMPLIFICADA>ESTANDAR». */
    java.util.List<String> rastro(UUID cuenta) {
        return dslFixtura
                .fetch(
                        """
                        SELECT (valor_anterior ->> 'nivel_debida_diligencia') || '>'
                               || (valor_nuevo ->> 'nivel_debida_diligencia') AS cambio
                          FROM comun.bitacora_evento
                         WHERE entidad = 'cuenta_billetera' AND entidad_id = ? AND accion = 'CAMBIO_ESTADO'
                           AND reservada
                         ORDER BY fecha_hora
                        """,
                        cuenta)
                .map(f -> f.get("cambio", String.class));
    }

    String consumidoEnElMes(UUID cuenta, String nivel) {
        return dslFixtura
                .fetchOne(
                        """
                        SELECT COALESCE(SUM(c.monto_acumulado), 0)::numeric(16,2) || ' en ' || COALESCE(SUM(c.cantidad_acumulada), 0)
                          FROM nucleo_financiero.consumo_limite c
                          JOIN catalogo.limite_operativo_billetera l ON l.id = c.limite_id
                         WHERE c.cuenta_billetera_id = ? AND l.ventana = 'MES' AND l.nivel_debida_diligencia = ?
                        """,
                        cuenta,
                        nivel)
                .get(0, String.class);
    }
}
