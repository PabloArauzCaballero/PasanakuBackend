package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.EntradaLote;
import bo.aportaya.notificaciones.trabajos.DespachoDeLaCola;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * B-24 / R9-02 · CU-83 con un envio «veneno», con el rol de produccion y SIN transaccion de afuera: asi lo llama el
 * trabajo programado ({@code DespachoDeLaCola}).
 *
 * <p>El veneno es un envio cuyo registro no se puede escribir (un disparador de prueba rechaza cualquier UPDATE de su
 * fila en {@code envio_notificacion}): representa cualquier error al marcar. Antes, ese envio deshacia el lote entero
 * —tambien el contador y la cola muerta— y cada lote volvia a mandar los mensajes ya aceptados, sin fin.
 */
class CU83VenenoRolRealTest extends BaseDeVenenoRolReal {

    @Test
    @DisplayName(
            "rls: Dado un lote con un envío bueno y uno veneno (no se puede marcar), con el rol real y sin transacción de"
                    + " afuera · Cuando se despacha hasta vaciar la cola · Entonces el bueno sale UNA vez y queda"
                    + " ENVIADO, y el veneno agota sus intentos y termina en cola muerta")
    void elVenenoTerminaEnColaMuertaYElBuenoSaleUnaVez() {
        UUID proveedor = fixtura.proveedor("SANO", "IN_APP", 1, GRATIS, 99, true);
        UUID bueno = envioEnCola(proveedor, 3);
        UUID veneno = envioEnCola(proveedor, 3);
        envenenar(veneno);

        for (int vuelta = 1; vuelta <= 6; vuelta++) {
            despacho.ejecutar(new EntradaLote("OBLIGATORIO", 10), sistema());
            pasaElTiempo();
        }

        assertThat(vecesQueSalio(bueno)).isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM notificaciones.envio_notificacion WHERE id = ? AND estado = 'ENVIADO'",
                        bueno))
                .isEqualTo(1);
        // El veneno sale una vez por intento (3), siempre con la MISMA clave: el proveedor lo reconoce.
        assertThat(vecesQueSalio(veneno)).isEqualTo(3);
        assertThat(recibidos.stream().filter(r -> r.startsWith(veneno + "|")).distinct())
                .containsExactly(veneno + "|idem-" + veneno);
        assertThat(contar("SELECT count(*)::int FROM notificaciones.cola_envio WHERE envio_id = ?", veneno))
                .isZero();
        assertThat(contar(
                        "SELECT count(*)::int FROM notificaciones.cola_muerta WHERE envio_id = ? AND motivo = 'AGOTADOS_LOS_REINTENTOS'",
                        veneno))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rls: Cuando sale un envío, la reserva (intentos + 1 y bloqueada_hasta) ya está confirmada y otra conexión la"
                    + " ve: el envío ocurre fuera de la transacción que lo tomó")
    void laReservaSeConfirmaAntesDeEnviar() {
        UUID proveedor = fixtura.proveedor("SANO", "IN_APP", 1, GRATIS, 99, true);
        UUID envio = envioEnCola(proveedor, 3);

        despacho.ejecutar(new EntradaLote("OBLIGATORIO", 10), sistema());

        assertThat(vistoAlEnviar).containsExactly("1|true");
        assertThat(recibidos).containsExactly(envio + "|idem-" + envio);
        assertThat(contar("SELECT count(*)::int FROM notificaciones.cola_envio WHERE envio_id = ?", envio))
                .isZero();
    }

    @Test
    @DisplayName(
            "rls: Dados envíos en la partición obligatoria y en la masiva · Cuando corre el trabajo de despacho con el"
                    + " rol real · Entonces salen los dos, una vez cada uno, y la cola queda vacía")
    void elTrabajoDespachaTodasLasParticiones() {
        UUID proveedor = fixtura.proveedor("SANO", "IN_APP", 1, GRATIS, 99, true);
        UUID urgente = envioEnCola(proveedor, 3, "OBLIGATORIO");
        UUID masivo = envioEnCola(proveedor, 3, "MASIVO");

        new DespachoDeLaCola(despacho, 10, Duration.ofSeconds(2), Duration.ofMinutes(2), metricas).despachar();

        assertThat(vecesQueSalio(urgente)).isEqualTo(1);
        assertThat(vecesQueSalio(masivo)).isEqualTo(1);
        assertThat(((Number) dslFixtura.fetchValue("SELECT count(*) FROM notificaciones.cola_envio")).intValue())
                .isZero();
    }

    @Test
    @DisplayName(
            "rls: R9-07 · Dado un envío que ya agotó sus intentos y que cola_muerta no acepta, otro sano detrás en la"
                    + " misma partición y otro en la transaccional · Cuando el trabajo de despacho corre tres vueltas"
                    + " · Entonces el sano y el transaccional salen una vez cada uno, el sano gasta un solo intento,"
                    + " el veneno no corta nada y queda contado en la métrica de envíos atascados (R9-10)")
    void unEnvioQueNoEntraAColaMuertaNoCortaElLoteNiLasParticiones() {
        UUID proveedor = fixtura.proveedor("SANO", "IN_APP", 1, GRATIS, 99, true);
        UUID veneno = envioEnCola(proveedor, 1, "OBLIGATORIO", 1, 10);
        UUID sano = envioEnCola(proveedor, 3, "OBLIGATORIO", 0, 5);
        UUID transaccional = envioEnCola(proveedor, 3, "TRANSACCIONAL", 0, 5);
        String nombre = "tg_sin_cola_muerta_" + veneno.toString().substring(0, 8);
        dslFixtura.execute("CREATE OR REPLACE FUNCTION public.fn_prueba_sin_cola_muerta() RETURNS trigger"
                + " LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'cola_muerta no acepta este envio (prueba)'; END $$");
        dslFixtura.execute("CREATE TRIGGER " + nombre + " BEFORE INSERT ON notificaciones.cola_muerta FOR EACH ROW"
                + " WHEN (NEW.envio_id = '" + veneno + "'::uuid) EXECUTE FUNCTION public.fn_prueba_sin_cola_muerta()");
        try {
            DespachoDeLaCola trabajo =
                    new DespachoDeLaCola(despacho, 10, Duration.ofSeconds(2), Duration.ofMinutes(2), metricas);
            for (int vuelta = 1; vuelta <= 3; vuelta++) {
                try {
                    trabajo.despachar();
                } catch (RuntimeException seCorto) {
                    // Lo que se mide es el efecto: si la vuelta se corta, los envios de abajo no salen.
                }
                pasaElTiempo();
            }
        } finally {
            dslFixtura.execute("DROP TRIGGER IF EXISTS " + nombre + " ON notificaciones.cola_muerta");
        }

        assertThat(vecesQueSalio(sano)).isEqualTo(1);
        assertThat(vecesQueSalio(transaccional)).isEqualTo(1);
        assertThat(vecesQueSalio(veneno)).isZero();
        assertThat(((Number) dslFixtura.fetchValue(
                                "SELECT intentos FROM notificaciones.envio_notificacion WHERE id = ?", sano))
                        .intValue())
                .isEqualTo(1);
        assertThat(contar("SELECT count(*)::int FROM notificaciones.cola_envio WHERE envio_id = ?", veneno))
                .isEqualTo(1);
        // R9-10: no queda mudo. La metrica que mira operaciones lo cuenta.
        assertThat(metricas.get("aportaya.notificaciones.envios_atascados")
                        .gauge()
                        .value())
                .isEqualTo(1.0);
    }
}
