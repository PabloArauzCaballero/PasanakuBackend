package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.publicidad.consumo.ConsumidorDeVentasEnElLocalKafka;
import bo.aportaya.publicidad.socios.infraestructura.VinculosDelSocioRepositorio;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El pago con QR en el local: {@code publicidad.venta_en_local} sale de {@code qr_pagado}. PostgreSQL real, rol real. */
class VentaEnElLocalRepositorioTest extends BaseDeCompras {

    private ConsumidorDeVentasEnElLocalKafka ventas;

    @BeforeEach
    void armarVentas() {
        ventas = new ConsumidorDeVentasEnElLocalKafka(
                new Datos(dsl),
                transaccion.getTransactionManager(),
                new VinculosDelSocioRepositorio(),
                new bo.aportaya.plataforma.mensajeria.Outbox("publicidad"));
    }

    private int pagado(UUID evento, UUID transaccionId, String negocio) {
        String cuerpo = "{\"transaccionId\":\"%s\",\"monto\":\"20.00\",\"moneda\":\"BOB\",\"socioComercialId\":\"%s\"}"
                .formatted(transaccionId, negocio);
        return ventas.procesar(evento, UUID.randomUUID(), Instant.parse("2026-12-30T15:00:00Z"), cuerpo);
    }

    private List<JsonNode> publicados(UUID transaccionId) throws IOException {
        List<JsonNode> todos = new ArrayList<>();
        for (var fila : dslFixtura.fetch(
                """
                SELECT payload::text FROM publicidad.evento_dominio
                 WHERE tipo = 'publicidad.venta_en_local' AND agregado_id = ?
                """,
                transaccionId)) {
            todos.add(JSON.readTree(fila.get(0, String.class)));
        }
        return todos;
    }

    @Test
    @DisplayName("avisa a quien atiende las ventas, sin importe, una sola vez aunque el evento se repita")
    void unaVez() throws IOException {
        UUID evento = UUID.randomUUID();
        UUID transaccionId = UUID.randomUUID();

        assertThat(pagado(evento, transaccionId, socio.toString())).isEqualTo(1);
        assertThat(pagado(evento, transaccionId, socio.toString())).isZero();

        var avisos = publicados(transaccionId);
        assertThat(avisos).hasSize(1);
        assertThat(avisos.getFirst().path("destinatariosDelNegocio").get(0).asText())
                .isEqualTo(representante.toString());
        assertThat(avisos.getFirst().toString()).doesNotContain("20.00");

        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(raiz.resolve("contratos/pactos"))) {
            raiz = raiz.getParent();
        }
        var pacto = JSON.readTree(
                Files.readString(raiz.resolve("contratos/pactos/publicidad-notificaciones-venta-en-local.json")));
        pacto.path("consumidorExige").forEach(c -> assertThat(avisos.getFirst().hasNonNull(c.asText()))
                .as(c.asText())
                .isTrue());
    }

    @Test
    @DisplayName("un pago entre personas o un negocio sin nadie que atienda no publican nada")
    void sinAQuien() throws IOException {
        UUID entrePersonas = UUID.randomUUID();
        UUID sinEquipo = UUID.randomUUID();

        assertThat(pagado(UUID.randomUUID(), entrePersonas, "")).isZero();
        assertThat(pagado(UUID.randomUUID(), sinEquipo, fixtura.socio("ACTIVO").toString()))
                .isZero();

        assertThat(publicados(entrePersonas)).isEmpty();
        assertThat(publicados(sinEquipo)).isEmpty();
    }

    @Test
    @DisplayName("rechaza un cuerpo ilegible o sin transaccion: va a la cola de fallos")
    void ilegible() {
        for (String cuerpo : new String[] {"no es json", "[]", "{\"socioComercialId\":\"" + socio + "\"}"}) {
            assertThatThrownBy(() -> ventas.procesar(UUID.randomUUID(), UUID.randomUUID(), Instant.now(), cuerpo))
                    .as(cuerpo)
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
