package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote;
import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.AdaptadorMensajeria;
import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.EntradaLote;
import bo.aportaya.notificaciones.trabajos.DespachoDeLaCola;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R9-07 / R9-09 · CU-83 con el rol de produccion y SIN transaccion de afuera: un envio que no entra ni a cola muerta
 * no corta el lote ni las particiones, una reserva vencida con otra replica no duplica mensajes, y un proveedor que no
 * contesta a tiempo no cuelga el despacho. El armado comun esta en {@link BaseDeDespachoConRolReal}.
 */
class CU83ReservaRolRealTest extends BaseDeDespachoConRolReal {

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

    @Test
    @DisplayName(
            "rls: R9-09 · Dado un proveedor lento y una reserva que vence a mitad del lote · Cuando otra réplica toma"
                    + " la cola mientras la primera todavía está enviando · Entonces cada mensaje sale una sola vez")
    void conReservaVencidaYOtraReplicaCadaMensajeSaleUnaVez() {
        UUID proveedor = fixtura.proveedor("SANO", "IN_APP", 1, GRATIS, 99, true);
        List<UUID> envios = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            envios.add(envioEnCola(proveedor, 3, "OBLIGATORIO", 0, 10 - i));
        }
        List<String> salidas = java.util.Collections.synchronizedList(new ArrayList<>());
        CU83DespacharLote[] otraReplica = new CU83DespacharLote[1];
        Thread[] hiloDeLaOtra = new Thread[1];
        java.util.concurrent.atomic.AtomicInteger enviadosPorLaPrimera =
                new java.util.concurrent.atomic.AtomicInteger();
        AdaptadorMensajeria lento = (codigo, canal, destinatario, envioId, clave) -> {
            salidas.add(envioId.toString());
            dormir(400);
            return new AdaptadorMensajeria.Resultado(true, "msg-" + envioId, null);
        };
        AdaptadorMensajeria primeraReplica = (codigo, canal, destinatario, envioId, clave) -> {
            var r = lento.enviar(codigo, canal, destinatario, envioId, clave);
            if (enviadosPorLaPrimera.incrementAndGet() == 3) {
                // Ya paso mas de 1 s desde que la primera tomo el lote: su reserva vencio. Entra la otra replica, en
                // su propio hilo (otro proceso), mientras la primera sigue con su lote.
                hiloDeLaOtra[0] = Thread.ofPlatform()
                        .start(() -> otraReplica[0].ejecutar(new EntradaLote("OBLIGATORIO", 10), sistema()));
            }
            return r;
        };
        CU83DespacharLote primera = despachoCon(Duration.ofSeconds(1), primeraReplica);
        otraReplica[0] = despachoCon(Duration.ofSeconds(1), lento);

        primera.ejecutar(new EntradaLote("OBLIGATORIO", 10), sistema());
        try {
            hiloDeLaOtra[0].join(30_000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        assertThat(hiloDeLaOtra[0].isAlive()).isFalse();
        for (UUID envio : envios) {
            assertThat(salidas.stream().filter(envio.toString()::equals).count())
                    .as(envio.toString())
                    .isEqualTo(1);
        }
        assertThat(contar("SELECT count(*)::int FROM notificaciones.cola_envio WHERE envio_id = ?", envios.get(4)))
                .isZero();
    }

    @Test
    @DisplayName(
            "rls: R9-09 · Dado un proveedor que no contesta dentro del tiempo máximo · Cuando se despacha con el rol"
                    + " real · Entonces el envío no queda colgado: cuenta como no aceptado y vuelve a la cola con un"
                    + " intento gastado")
    void unProveedorQueNoContestaATiempoNoCuelgaElDespacho() {
        UUID proveedor = fixtura.proveedor("SANO", "IN_APP", 1, GRATIS, 99, true);
        UUID envio = envioEnCola(proveedor, 3);
        AdaptadorMensajeria colgado = (codigo, canal, destinatario, envioId, clave) -> {
            recibidos.add(envioId + "|" + clave);
            dormir(3_000);
            return new AdaptadorMensajeria.Resultado(true, "tarde-" + envioId, null);
        };

        var salida =
                despachoCon(Duration.ofSeconds(1), colgado).ejecutar(new EntradaLote("OBLIGATORIO", 10), sistema());

        assertThat(salida.detalle()).singleElement().satisfies(d -> assertThat(d.estado())
                .isEqualTo("EN_COLA"));
        assertThat(dslFixtura.fetchValue(
                        "SELECT codigo_error FROM notificaciones.envio_notificacion WHERE id = ?", envio))
                .isEqualTo("TIEMPO_AGOTADO");
        assertThat(contar("SELECT intentos::int FROM notificaciones.cola_envio WHERE envio_id = ?", envio))
                .isEqualTo(1);
    }
}
