package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte.EntradaCobro;
import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Carril I · contrato del productor de {@code aportes.aporte_cobrado}: lo que {@code nucleo-financiero} CONSUME para mover el dinero.
 * El importe nunca viaja sin su moneda (regla 91.1.2) y el evento nombra quien paga, la obligacion, el pago, el grupo y el canal.
 */
class CU21EventoDeAporteTest extends BaseDeAportes {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    @Test
    @DisplayName(
            "cuadre: el evento aporte_cobrado lleva monto, moneda, canal, usuario, obligacion, pago, grupo y participante")
    void elEventoTrae_todoLoQueNucleoNecesita() {
        var usuario = fixtura.usuario();
        var obligacion = fixtura.obligacion(usuario, "500.00", 10);
        var ctx = contextoDe(usuario);
        var salida = transaccion.execute(t -> cobroCU.acreditar(
                new EntradaCobro(
                        "cob-evento",
                        obligacion.id(),
                        Dinero.de("500.00", Moneda.BOB),
                        Dinero.de("0.00", Moneda.BOB),
                        "BILLETERA_MOVIL",
                        "ref-evento",
                        Optional.empty(),
                        true),
                ctx));

        var carga = dsl.fetchOne(
                """
                SELECT payload->>'monto', payload->>'moneda', payload->>'canal', payload->>'usuarioId',
                       payload->>'obligacionId', payload->>'pagoId', payload->>'grupoId', payload->>'participanteId'
                  FROM aportes.evento_dominio WHERE tipo = 'aportes.aporte_cobrado' AND agregado_id = ?
                """,
                obligacion.id());

        assertThat(List.of(
                        carga.get(0),
                        carga.get(1),
                        carga.get(2),
                        carga.get(3),
                        carga.get(4),
                        carga.get(5),
                        carga.get(6)))
                .containsExactly(
                        "500.00",
                        "BOB",
                        "BILLETERA_MOVIL",
                        usuario.toString(),
                        obligacion.id().toString(),
                        salida.pagoId().toString(),
                        obligacion.grupoId().toString());
        assertThat(carga.get(7)).isNotNull();
    }

    private String tipoEnElEvento(UUID obligacionId) {
        return dsl.fetchOne(
                        """
                        SELECT payload->>'tipo' FROM aportes.evento_dominio
                         WHERE tipo = 'aportes.aporte_cobrado' AND agregado_id = ?
                        """,
                        obligacionId)
                .get(0, String.class);
    }

    private void pagar(UUID obligacionId, String monto, String clave, UUID usuario) {
        pagar(obligacionId, monto, clave, usuario, Optional.empty());
    }

    private void pagar(
            UUID obligacionId, String monto, String clave, UUID usuario, Optional<HechosDeGrupos.Rotulo> rotulo) {
        transaccion.execute(t -> cobroCU.acreditar(
                new EntradaCobro(
                        clave,
                        obligacionId,
                        Dinero.de(monto, Moneda.BOB),
                        Dinero.de("0.00", Moneda.BOB),
                        "BILLETERA_MOVIL",
                        "ref-" + clave,
                        Optional.empty(),
                        true,
                        rotulo),
                contextoDe(usuario)));
    }

    private JsonNode cargaDe(UUID obligacionId) throws IOException {
        return new ObjectMapper()
                .readTree(dsl.fetchOne(
                                """
                                SELECT payload::text FROM aportes.evento_dominio
                                 WHERE tipo = 'aportes.aporte_cobrado' AND agregado_id = ?
                                """,
                                obligacionId)
                        .get(0, String.class));
    }

    @Test
    @DisplayName(
            "Dado el pago de la cuota del período 2 de un grupo que grupos informa con su nombre · Cuando aportes avisa que "
                    + "el aporte se cobró · Entonces el aviso trae el nombre del grupo y el número del período, además de lo "
                    + "que ya traía")
    void elEventoTrae_elRotuloDelPeriodo() throws IOException {
        var usuario = fixtura.usuario();
        var obligacion = fixtura.obligacion(usuario, "500.00", 10);

        pagar(
                obligacion.id(),
                "500.00",
                "cob-rotulo",
                usuario,
                Optional.of(new HechosDeGrupos.Rotulo("Pasanaku sintetico B58", 2)));

        JsonNode carga = cargaDe(obligacion.id());
        assertThat(carga.path("grupoNombre").asText()).isEqualTo("Pasanaku sintetico B58");
        assertThat(carga.path("periodoNumero").isInt()).isTrue();
        assertThat(carga.path("periodoNumero").asInt()).isEqualTo(2);
        assertThat(carga.path("usuarioId").asText()).isEqualTo(usuario.toString());
        assertThat(carga.path("monto").asText()).isEqualTo("500.00");
    }

    @Test
    @DisplayName(
            "Dado el pago de una cuota cuyo nombre de grupo y número de período grupos no informó · Cuando aportes avisa "
                    + "que el aporte se cobró · Entonces el aviso sale como antes, sin nombre de grupo ni número de período "
                    + "supuestos")
    void sinRotulo_elEventoSaleComoEnV1() throws IOException {
        var usuario = fixtura.usuario();
        var obligacion = fixtura.obligacion(usuario, "500.00", 10);

        pagar(obligacion.id(), "500.00", "cob-sin-rotulo", usuario);

        JsonNode carga = cargaDe(obligacion.id());
        assertThat(carga.has("grupoNombre")).isFalse();
        assertThat(carga.has("periodoNumero")).isFalse();
        assertThat(carga.path("pagoId").asText()).isNotBlank();
    }

    @Test
    @DisplayName("cuadre: el evento lleva el tipo de la obligación — un aporte periódico viaja como APORTE_PERIODICO")
    void elEventoTrae_elTipo_deUnAporte() {
        var usuario = fixtura.usuario();
        var obligacion = fixtura.obligacion(usuario, "500.00", 10);

        pagar(obligacion.id(), "500.00", "cob-tipo-aporte", usuario);

        assertThat(tipoEnElEvento(obligacion.id())).isEqualTo("APORTE_PERIODICO");
    }

    @Test
    @DisplayName("cuadre: pagar un recargo por mora publica tipo RECARGO_MORA — es lo que lo separa del pozo")
    void elEventoTrae_elTipo_deUnRecargo() {
        var usuario = fixtura.usuario();
        var vencida = fixtura.obligacion(usuario, "500.00", -10);
        fixtura.politicaDeMora(vencida.grupoId(), 0, "PORCENTUAL", "3.00", "100.00");
        var recargos = transaccion.execute(t -> cobroCU.generarRecargos(contextoDe(usuario)));
        UUID recargoId = recargos.obligacionesDeRecargo().get(0);

        pagar(recargoId, "15.00", "cob-tipo-recargo", usuario);

        assertThat(tipoEnElEvento(recargoId)).isEqualTo("RECARGO_MORA");
    }

    private String fondoNoAlcanzoEnElEvento(UUID recargoId) {
        return dsl.fetchOne(
                        "SELECT payload->>'fondoNoAlcanzo' FROM aportes.evento_dominio WHERE tipo = 'aportes.aporte_cobrado' AND agregado_id = ?",
                        recargoId)
                .get(0, String.class);
    }

    @Test
    @DisplayName(
            "cuadre: D34 · el recargo de una cuota que el fondo NO cubrio sale con fondoNoAlcanzo=true: es de quien espero")
    void elRecargoDeUnaCuotaSinCubrirVaAQuienEspero() {
        var usuario = fixtura.usuario();
        var vencida = fixtura.obligacion(usuario, "500.00", -10);
        fixtura.politicaDeMora(vencida.grupoId(), 0, "PORCENTUAL", "3.00", "100.00");
        UUID recargoId = transaccion
                .execute(t -> cobroCU.generarRecargos(contextoDe(usuario)))
                .obligacionesDeRecargo()
                .get(0);

        pagar(recargoId, "15.00", "cob-fondo-no-alcanzo", usuario);

        assertThat(fondoNoAlcanzoEnElEvento(recargoId)).isEqualTo("true");
    }

    @Test
    @DisplayName(
            "cuadre: D34 · el recargo de una cuota que el fondo cubrio entera sale con fondoNoAlcanzo=false: es del fondo del grupo")
    void elRecargoDeUnaCuotaCubiertaVaAlFondo() {
        var usuario = fixtura.usuario();
        var vencida = fixtura.obligacion(usuario, "500.00", -10);
        fixtura.politicaDeMora(vencida.grupoId(), 0, "PORCENTUAL", "3.00", "100.00");
        UUID recargoId = transaccion
                .execute(t -> cobroCU.generarRecargos(contextoDe(usuario)))
                .obligacionesDeRecargo()
                .get(0);
        // El fondo cubrio la cuota entera DESPUES de generado el recargo (el moroso se la debe al fondo).
        dsl.execute(
                "UPDATE aportes.obligacion_aporte SET monto_cubierto_garantia = monto_esperado WHERE id = ?",
                vencida.id());

        pagar(recargoId, "15.00", "cob-fondo-si-alcanzo", usuario);

        assertThat(fondoNoAlcanzoEnElEvento(recargoId)).isEqualTo("false");
    }

    @Test
    @DisplayName("cuadre: D34 · un aporte comun no lleva fondoNoAlcanzo: el campo es solo de un recargo")
    void unAporteComunNoLoLleva() {
        var usuario = fixtura.usuario();
        var obligacion = fixtura.obligacion(usuario, "500.00", 10);

        pagar(obligacion.id(), "500.00", "cob-aporte-sin-campo", usuario);

        assertThat(fondoNoAlcanzoEnElEvento(obligacion.id())).isNull();
    }

    @Test
    @DisplayName(
            "cuadre: pacto con nucleo-financiero · productor: el cobro de un recargo publica TODOS los campos del pacto"
                    + " aporte_cobrado v2, con el importe en dos decimales y el tipo RECARGO_MORA del ejemplo")
    void cumpleElPactoConNucleo() throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        String archivo = "contratos/pactos/aportes-nucleo-financiero-aporte-cobrado.json";
        while (raiz != null && !Files.isRegularFile(raiz.resolve(archivo))) {
            raiz = raiz.getParent();
        }
        JsonNode pacto = new ObjectMapper().readTree(Files.readString(raiz.resolve(archivo), StandardCharsets.UTF_8));
        var usuario = fixtura.usuario();
        var vencida = fixtura.obligacion(usuario, "500.00", -10);
        fixtura.politicaDeMora(vencida.grupoId(), 0, "PORCENTUAL", "3.00", "100.00");
        UUID recargoId = transaccion
                .execute(t -> cobroCU.generarRecargos(contextoDe(usuario)))
                .obligacionesDeRecargo()
                .get(0);
        pagar(
                recargoId,
                "15.00",
                "cob-pacto-nucleo",
                usuario,
                Optional.of(new HechosDeGrupos.Rotulo(
                        pacto.path("ejemplo").path("grupoNombre").asText(),
                        pacto.path("ejemplo").path("periodoNumero").asInt())));

        String payload = dsl.fetchOne(
                        "SELECT payload::text FROM aportes.evento_dominio WHERE tipo = ? AND agregado_id = ?",
                        pacto.path("tipo").asText(),
                        recargoId)
                .get(0, String.class);
        JsonNode emitido = new ObjectMapper().readTree(payload);
        var campos = new ArrayList<String>();
        pacto.path("campos").fieldNames().forEachRemaining(campos::add);
        for (String campo : campos) {
            assertThat(emitido.has(campo)).as("el evento trae " + campo).isTrue();
        }
        assertThat(emitido.path("monto").asText()).matches("^[0-9]+[.][0-9]{2}$");
        assertThat(emitido.path("tipo").asText())
                .isEqualTo(pacto.path("ejemplo").path("tipo").asText());
        assertThat(pacto.path("agregado").asText()).isEqualTo("obligacion_aporte");
    }

    @Test
    @DisplayName(
            "cuadre: pacto con notificaciones (R8-26) · productor: el cobro publica los campos que notificaciones exige y"
                    + " el rotulo v2 (grupoNombre texto no vacio + periodoNumero entero >= 1, juntos) del ejemplo")
    void cumpleElPactoConNotificaciones() throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        String archivo = "contratos/pactos/aportes-notificaciones-aporte-cobrado.json";
        while (raiz != null && !Files.isRegularFile(raiz.resolve(archivo))) {
            raiz = raiz.getParent();
        }
        assertThat(raiz).as("el pacto " + archivo + " esta en el repositorio").isNotNull();
        JsonNode pacto = new ObjectMapper().readTree(Files.readString(raiz.resolve(archivo), StandardCharsets.UTF_8));
        assertThat(pacto.path("productor").asText()).isEqualTo("aportes");
        assertThat(pacto.path("consumidor").asText()).isEqualTo("notificaciones");
        var usuario = fixtura.usuario();
        var obligacion = fixtura.obligacion(usuario, "25.00", 10);
        pagar(
                obligacion.id(),
                "25.00",
                "cob-pacto-notificaciones",
                usuario,
                Optional.of(new HechosDeGrupos.Rotulo(
                        pacto.path("ejemplo").path("grupoNombre").asText(),
                        pacto.path("ejemplo").path("periodoNumero").asInt())));

        String payload = dsl.fetchOne(
                        "SELECT payload::text FROM aportes.evento_dominio WHERE tipo = ? AND agregado_id = ?",
                        pacto.path("tipo").asText(),
                        obligacion.id())
                .get(0, String.class);
        JsonNode emitido = new ObjectMapper().readTree(payload);
        for (JsonNode exigido : pacto.path("consumidorExige")) {
            assertThat(emitido.hasNonNull(exigido.asText()))
                    .as("el evento trae " + exigido.asText())
                    .isTrue();
        }
        var campos = new ArrayList<String>();
        pacto.path("campos").fieldNames().forEachRemaining(campos::add);
        for (String campo : campos) {
            assertThat(emitido.has(campo)).as("el evento trae " + campo).isTrue();
        }
        assertThat(emitido.path("usuarioId").asText()).isEqualTo(usuario.toString());
        assertThat(emitido.path("monto").asText()).matches("^[0-9]+[.][0-9]{2}$");
        assertThat(emitido.path("grupoNombre").isTextual()).isTrue();
        assertThat(emitido.path("grupoNombre").asText()).isNotBlank();
        assertThat(emitido.path("periodoNumero").isIntegralNumber()).isTrue();
        assertThat(emitido.path("periodoNumero").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(pacto.path("agregado").asText()).isEqualTo("obligacion_aporte");
    }
}
