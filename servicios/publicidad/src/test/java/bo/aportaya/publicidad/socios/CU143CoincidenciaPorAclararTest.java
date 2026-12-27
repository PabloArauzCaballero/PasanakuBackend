package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.socios.aplicacion.CoincidenciasDeSocio;
import bo.aportaya.publicidad.socios.dominio.CoincidenciaDeSocio;
import bo.aportaya.publicidad.socios.dominio.CribadoDeCumplimiento.Cribado;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.infraestructura.CoincidenciasRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.ConsumidorDeCribadosKafka;
import bo.aportaya.publicidad.socios.infraestructura.ConsumidorDeCribadosLiberadosKafka;
import bo.aportaya.publicidad.socios.infraestructura.ControlesEnListasRepositorio.TodaviaSinAnotar;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Condicion 168 (R-PUB-35) · cumplimiento confirmo una coincidencia y aca no hay control: el negocio queda frenado en el
 * acto, sin inventar el control. PostgreSQL real.
 */
class CU143CoincidenciaPorAclararTest extends BaseDeSocios {

    private final ConsumidorDeCribadosKafka resueltos =
            new ConsumidorDeCribadosKafka(datos, controlesRepo, frenoRepo, transacciones, Reloj.delSistema());
    private final ConsumidorDeCribadosLiberadosKafka liberados =
            new ConsumidorDeCribadosLiberadosKafka(datos, controlesRepo, frenoRepo, transacciones, Reloj.delSistema());
    private final UUID evento = UUID.randomUUID();
    private final UUID cribado = UUID.randomUUID();
    private final UUID oficial = usuario();

    /** La confirmacion llega sin control: se rechaza para reintentar y deja la marca. */
    private void confirmadaSinControl(UUID socio) {
        assertThatThrownBy(() -> avisar(socio, evento, "CONFIRMADA")).isInstanceOf(TodaviaSinAnotar.class);
    }

    private boolean avisar(UUID socio, UUID id, String resultado) {
        return resueltos.procesar(
                id,
                UUID.randomUUID(),
                "{\"cribadoId\":\"%s\",\"referenciaId\":\"%s\",\"resultado\":\"%s\",\"resueltoPor\":\"%s\"}"
                        .formatted(cribado, socio, resultado, oficial));
    }

    private boolean liberar(UUID socio, UUID quien) {
        return liberados.procesar(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "{\"cribadoId\":\"%s\",\"referenciaId\":\"%s\",\"liberadoPor\":\"%s\"}"
                        .formatted(cribado, socio, quien));
    }

    private UUID sinCribar(UUID operador) {
        UUID socio = socioNuevo();
        UUID rep = usuario();
        identidad.niveles.put(rep, "INTERMEDIO");
        designar(socio, rep, sesionDe(operador));
        return socio;
    }

    /** Vuelve a pedir el mismo control y cumplimiento contesta {@code resultado}. */
    private void aparece(UUID socio, UUID operador, String resultado) {
        String clave = UUID.randomUUID().toString();
        cumplimiento.porClave.put(clave, new Cribado(cribado, resultado, false));
        cribar(socio, clave, sesionDe(operador));
    }

    private String marca() {
        return uno("SELECT estado FROM publicidad.coincidencia_por_aclarar WHERE cribado_id = ?", cribado);
    }

    private static String avisos(UUID socio) {
        return uno(
                """
                SELECT coalesce(string_agg(split_part(tipo, '_', 2), ',' ORDER BY (payload ->> 'version')::bigint), '')
                  FROM publicidad.evento_dominio
                 WHERE agregado_id = ? AND tipo IN ('publicidad.socio_frenado', 'publicidad.socio_liberado')
                """,
                socio);
    }

    private List<CoincidenciaDeSocio> bandeja(UUID quien) {
        return new CoincidenciasDeSocio(
                        tx, new CoincidenciasRepositorio(), vinculos, frenoRepo, enCumplimiento, metricas)
                .listar(true, 50, null, sesionDe(quien)).items().stream()
                        .filter(c -> c.cribadoId().equals(cribado))
                        .toList();
    }

    @Test
    @DisplayName(
            "fuera de orden: confirmada y nunca aparece el control; el negocio que ya vendía queda frenado en el acto, una vez, "
                    + "y Cumplimiento lo ve")
    void nuncaAparece() {
        UUID socio = socioActivoConProducto();
        confirmadaSinControl(socio);
        confirmadaSinControl(socio);
        assertThat(frenado(socio)).isTrue();
        assertThat(uno("SELECT publicidad.socio_verificado(?)", socio)).isEqualTo("false");
        assertThat(avisos(socio)).isEqualTo("frenado");
        assertThat(contar("SELECT count(*) FROM publicidad.cribado_de_socio WHERE cribado_id = ?", cribado))
                .as("no se inventa el control")
                .isZero();
        assertThat(contar("SELECT count(*) FROM publicidad.evento_consumido WHERE id_evento = ?", evento))
                .isZero();
        assertThat(bandeja(usuario())).singleElement().satisfies(c -> {
            assertThat(c.porAclarar()).isTrue();
            assertThat(c.laConfirme()).isFalse();
        });
        assertThat(bandeja(oficial)).singleElement().matches(CoincidenciaDeSocio::laConfirme);
    }

    @Test
    @DisplayName(
            "fuera de orden: confirmada antes del control; al aparecer sigue frenado, ahora por el control, y se libera una vez")
    void apareceConfirmada() {
        UUID operador = usuario();
        UUID socio = sinCribar(operador);
        confirmadaSinControl(socio);
        aparece(socio, operador, "COINCIDENCIA_POTENCIAL");
        assertThat(frenado(socio)).as("sin resolver no levanta nada").isTrue();
        assertThat(marca()).isEqualTo("ABIERTA");
        assertThat(avisar(socio, evento, "CONFIRMADA")).isTrue();
        assertThat(marca()).isEqualTo("TRASLADADA");
        assertThat(frenado(socio)).isTrue();
        assertThat(bandeja(usuario())).singleElement().matches(c -> !c.porAclarar());
        assertThat(avisos(socio)).isEqualTo("frenado");
        assertThat(liberar(socio, usuario())).isTrue();
        assertThat(frenado(socio)).isFalse();
        assertThat(avisos(socio)).isEqualTo("frenado,liberado");
    }

    @Test
    @DisplayName(
            "fuera de orden: aparece el control y su resultado, pedido después, es negativo; se levanta sola, y la confirmada repetida "
                    + "no la reabre")
    void apareceNegativa() {
        UUID operador = usuario();
        UUID socio = sinCribar(operador);
        confirmadaSinControl(socio);
        aparece(socio, operador, "DESCARTADA");
        assertThat(marca()).isEqualTo("DESCARTADA");
        assertThat(frenado(socio)).isFalse();
        assertThat(avisos(socio)).isEqualTo("frenado,liberado");
        avisar(socio, evento, "CONFIRMADA");
        assertThat(frenado(socio)).isFalse();
    }

    @Test
    @DisplayName(
            "fuera de orden: lo negativo no levanta una confirmada posterior, ni con la respuesta en vuelo ni con el control ya "
                    + "anotado")
    void loNegativoDeAntes() {
        UUID operador = usuario();
        UUID socio = sinCribar(operador);
        // La confirmacion entra mientras cumplimiento todavia contesta lo de antes.
        cumplimiento.durante = () -> confirmadaSinControl(socio);
        aparece(socio, operador, "DESCARTADA");
        cumplimiento.durante = () -> {};
        assertThat(marca()).isEqualTo("ABIERTA");
        assertThat(frenado(socio)).isTrue();
        avisar(socio, evento, "CONFIRMADA");
        assertThat(frenado(socio)).isTrue();

        UUID otroNegocio = sinCribar(operador);
        UUID yaAnotado = controlAnotado(otroNegocio);
        fixtura.execute(
                "UPDATE publicidad.cribado_de_socio SET resultado = 'DESCARTADA', resuelto_en = now() WHERE cribado_id = ?",
                yaAnotado);
        resueltos.procesar(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "{\"cribadoId\":\"%s\",\"referenciaId\":\"%s\",\"resultado\":\"CONFIRMADA\"}"
                        .formatted(yaAnotado, otroNegocio));
        assertThat(frenado(otroNegocio)).isTrue();
    }

    @Test
    @DisplayName(
            "rechaza que la libere quien la confirmó o alguien del negocio, y que la apruebe quien la confirmó; otra persona la libera, y "
                    + "si el control aparece después nace liberado")
    void aMano() {
        UUID operador = usuario();
        UUID socio = sinCribar(operador);
        confirmadaSinControl(socio);
        UUID delNegocio = vinculado(socio, "ADMIN");
        for (UUID quien : List.of(oficial, delNegocio)) {
            assertThatThrownBy(() -> liberar(socio, quien)).isInstanceOf(RuntimeException.class);
        }
        assertThat(frenado(socio)).isTrue();
        UUID otra = usuario();
        assertThat(liberar(socio, otra)).isTrue();
        assertThat(marca()).isEqualTo("LIBERADA");
        assertThat(frenado(socio)).isFalse();
        assertThatThrownBy(() -> avisar(socio, evento, "CONFIRMADA")).isInstanceOf(TodaviaSinAnotar.class);
        assertThat(frenado(socio)).as("el aviso repetido no la reabre").isFalse();
        aparece(socio, operador, "COINCIDENCIA_POTENCIAL");
        assertThat(avisar(socio, evento, "CONFIRMADA")).isTrue();
        assertThat(frenado(socio)).isFalse();
        assertThat(uno("SELECT liberado_por::text FROM publicidad.cribado_de_socio WHERE cribado_id = ?", cribado))
                .isEqualTo(otra.toString());
    }

    @Test
    @DisplayName(
            "rechaza aprobar con una coincidencia por aclarar (409 AP-CU143-05), también en la base; cambiar al representante no la quita")
    void noSeAprueba() {
        UUID operador = usuario();
        UUID socio = expedienteCompleto(operador);
        confirmadaSinControl(socio);
        UUID aprueba = usuario();
        assertThatThrownBy(() -> resolver(socio, "APROBAR", null, sesionDe(aprueba)))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class,
                        e -> assertThat(e.detalle().get("faltantes")).isEqualTo(List.of("COINCIDENCIA_CONFIRMADA")));
        assertThatThrownBy(() -> fixtura.execute(
                        "UPDATE publicidad.expediente_kyb_socio SET estado = 'APROBADO', resuelto_por = ?, resuelto_en = now() WHERE socio_comercial_id = ?",
                        aprueba,
                        socio))
                .hasMessageContaining("R-PUB-35");
        UUID otro = usuario();
        identidad.niveles.put(otro, "INTERMEDIO");
        designar(socio, otro, sesionDe(operador));
        assertThat(frenado(socio)).isTrue();
    }
}
