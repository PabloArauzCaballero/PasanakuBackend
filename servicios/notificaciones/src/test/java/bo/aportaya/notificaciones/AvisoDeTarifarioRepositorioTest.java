package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.AvisoDeTarifarioModificado;
import bo.aportaya.notificaciones.aplicacion.AvisoDeTarifarioModificado.EnPreaviso;
import bo.aportaya.notificaciones.aplicacion.RecorridoDelAvisoDeTarifario;
import bo.aportaya.notificaciones.dominio.puertos.DuenoNoDisponible;
import bo.aportaya.notificaciones.dominio.puertos.PersonasALasQueLesRige;
import bo.aportaya.notificaciones.dominio.puertos.PersonasALasQueLesRige.Pagina;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-34 · el aviso de un precio nuevo: base real y catalogo sembrado. La lista de personas es un DOBLE (no hay contrato):
 * correcta, vacia y caida o mal armada (regla 65).
 */
class AvisoDeTarifarioRepositorioTest extends BaseDeAvisoDeAcceso {

    private final UUID tarifario = UUID.randomUUID();

    private EnPreaviso cambio(int dias) {
        return new EnPreaviso(tarifario, OffsetDateTime.parse("2027-01-27T03:00:00Z"), dias, UUID.randomUUID());
    }

    /** La bandeja tambien tiene su proveedor: sin ruta activa CU-80 no deja el aviso. */
    private static void conBandeja(Runnable escenario) {
        enTransaccionQueSeDeshace(() -> {
            fixtura.proveedor(
                    "BANDEJA_TARIFA_" + UUID.randomUUID().toString().substring(0, 8),
                    "IN_APP",
                    1,
                    java.math.BigDecimal.ZERO,
                    100,
                    true);
            escenario.run();
        });
    }

    private static RecorridoDelAvisoDeTarifario con(PersonasALasQueLesRige personas) {
        var avisos = new AvisoDeTarifarioModificado(
                new Datos(dsl), new NotificacionRepositorio(), despachoCU, Reloj.delSistema());
        return new RecorridoDelAvisoDeTarifario(personas, avisos);
    }

    /** Dos paginas; la primera persona se repite en la segunda. */
    private static PersonasALasQueLesRige dosPaginas(UUID una, UUID otra, UUID tercera) {
        return (t, desde, limite, c) ->
                desde == null ? new Pagina(List.of(una, otra), "2") : new Pagina(List.of(una, tercera), null);
    }

    private List<String> avisosGuardados() {
        return dsl.fetch("SELECT payload::text FROM notificaciones.evento_dominio WHERE agregado_id = ?", tarifario)
                .map(f -> f.get(0, String.class));
    }

    private static int enBandeja(UUID persona) {
        return (Integer) dsl.fetchValue(
                "SELECT count(*)::int FROM notificaciones.bandeja_entrada WHERE usuario_id = ?", persona);
    }

    private static List<UUID> tresPersonas() {
        return Stream.generate(fixtura::usuario).limit(3).toList();
    }

    @Test
    @DisplayName("un aumento deja el aviso a cada persona una vez y dice una sola vez que consta, aun con reentrega")
    void correcto() {
        conBandeja(() -> {
            var p = tresPersonas();
            var recorrido = con(dosPaginas(p.get(0), p.get(1), p.get(2)));
            var cambio = cambio(30);

            assertThat(comoServicio(() -> recorrido.recorrer(cambio))).isTrue();
            assertThat(comoServicio(() -> recorrido.recorrer(cambio))).isFalse();

            p.forEach(persona -> assertThat(enBandeja(persona)).isEqualTo(1));
            assertThat(avisosGuardados()).hasSize(1);
            assertThat(avisosGuardados().getFirst())
                    .contains("\"destinatarios\": \"3\"", "\"guardados\": \"3\"", "\"guardadoEn\"")
                    .doesNotContain(p.get(0).toString());
            assertThat((String) dsl.fetchValue(
                            "SELECT resumen FROM notificaciones.bandeja_entrada WHERE usuario_id = ?", p.get(0)))
                    .contains("26/01/2027")
                    .doesNotContain("{{");
        });
    }

    @Test
    @DisplayName("con correo verificado el aviso sale tambien por correo, una vez aun con reentrega")
    void porCorreo() {
        conBandeja(() -> {
            var persona = fixtura.usuario();
            fixtura.canalVerificado(persona, "CORREO", "tarifa-" + persona + "@ejemplo.test");
            var recorrido = con((t, desde, limite, c) -> new Pagina(List.of(persona), null));
            var cambio = cambio(30);

            comoServicio(() -> recorrido.recorrer(cambio));
            comoServicio(() -> recorrido.recorrer(cambio));

            assertThat((Integer) dsl.fetchValue(
                            """
                            SELECT count(*)::int FROM notificaciones.notificacion
                             WHERE usuario_id = ? AND contexto->>'canal' = 'CORREO'
                               AND estado IN ('EN_COLA', 'PROGRAMADA', 'ENVIADA', 'ENTREGADA', 'LEIDA')
                            """,
                            persona))
                    .isEqualTo(1);
        });
    }

    @Test
    @DisplayName("sin nadie no dice que consta; una baja o un cambio sin preaviso ni siquiera pregunta")
    void limite() {
        conBandeja(() -> {
            var vacia = con((t, desde, limite, c) -> new Pagina(List.of(), null));
            assertThat(comoServicio(() -> vacia.recorrer(cambio(30)))).isFalse();

            var nadiePregunta = con((t, desde, limite, c) -> {
                throw new AssertionError("un cambio sin preaviso no se avisa");
            });
            assertThat(comoServicio(() -> nadiePregunta.recorrer(cambio(0)))).isFalse();
            assertThat(avisosGuardados()).isEmpty();
        });
    }

    @Test
    @DisplayName("rechaza dar por avisado si la lista se corta a la mitad; al reintentar solo faltan los que faltaban")
    void listaCaida() {
        conBandeja(() -> {
            var p = tresPersonas();
            var cambio = cambio(30);
            var cortada = con((t, desde, limite, c) -> {
                if (desde != null) {
                    throw new DuenoNoDisponible("nucleo-financiero", "tiempo agotado");
                }
                return new Pagina(List.of(p.get(0), p.get(1)), "2");
            });

            assertThatThrownBy(() -> comoServicio(() -> cortada.recorrer(cambio)))
                    .isInstanceOf(DuenoNoDisponible.class);
            assertThat(avisosGuardados()).isEmpty();

            var entera = con(dosPaginas(p.get(0), p.get(1), p.get(2)));
            assertThat(comoServicio(() -> entera.recorrer(cambio))).isTrue();
            p.forEach(persona -> assertThat(enBandeja(persona)).isEqualTo(1));
            assertThat(avisosGuardados()).hasSize(1);
        });
    }

    @Test
    @DisplayName("rechaza una lista mal armada: pagina vacia que anuncia otra, o una marca que se repite")
    void listaMalArmada() {
        assertThatThrownBy(() -> new Pagina(List.of(), "2")).isInstanceOf(IllegalStateException.class);
        conBandeja(() -> {
            var persona = fixtura.usuario();
            var enVuelta = con((t, desde, limite, c) -> new Pagina(List.of(persona), "la misma"));

            assertThatThrownBy(() -> comoServicio(() -> enVuelta.recorrer(cambio(30))))
                    .isInstanceOf(IllegalStateException.class);
            assertThat(avisosGuardados()).isEmpty();
        });
    }

    @Test
    @DisplayName("lo que se publica trae los campos que tarifas exige en su pacto, todos como texto")
    void pacto() throws Exception {
        var json = new com.fasterxml.jackson.databind.ObjectMapper();
        var pacto = json.readTree(java.nio.file.Path.of(
                        "..", "..", "contratos", "pactos", "notificaciones-tarifas-aviso-de-tarifario-guardado.json")
                .toFile());
        var exigidos = new ArrayList<String>();
        pacto.path("consumidorExige").forEach(c -> exigidos.add(c.asText()));
        conBandeja(() -> {
            var persona = fixtura.usuario();
            var recorrido = con((t, desde, limite, c) -> new Pagina(List.of(persona), null));
            comoServicio(() -> recorrido.recorrer(cambio(30)));
            try {
                var carga = json.readTree(avisosGuardados().getFirst());
                var campos = new ArrayList<String>();
                carga.fieldNames().forEachRemaining(campos::add);
                assertThat(campos).containsExactlyInAnyOrder(exigidos.toArray(String[]::new));
                assertThat(campos).allMatch(c -> carga.get(c).isTextual());
            } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
                throw new IllegalStateException(e);
            }
        });
    }
}
