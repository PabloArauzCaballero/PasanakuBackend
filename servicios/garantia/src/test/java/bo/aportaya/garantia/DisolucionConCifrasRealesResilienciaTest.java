package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.CU67DisolverConCifrasDeSusDuenos;
import bo.aportaya.garantia.infraestructura.CifrasDeLosDuenosPorHttp;
import bo.aportaya.garantia.infraestructura.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.pruebas.DependidoDeEnsayo;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * CU-67 (dec8, decision de Pablo 2026-12-10) · disolver con las cifras REALES de sus tres duenos: el adaptador
 * {@link CifrasDeLosDuenosPorHttp} contra tres servidores locales (los duenos, con la forma de sus pactos) y la
 * disolucion contra PostgreSQL real. Los duenos son dobles de red declarados (regla 65); lo que NO se prueba aqui es su
 * calculo, que prueban sus propias pruebas de integracion (CU67AportadoDelGrupoTest, CU67RecibidoDelGrupoTest,
 * MasaDelGrupoRepositorioTest).
 *
 * <p>Tres participantes con 2.000,00 aportados cada uno; el primero cobro 5.900,00 NETOS (6.000,00 de bolsa menos 100,00
 * de deducciones); la masa del mayor es 100,00 (6.000,00 aportados − 5.900,00 entregados). Posicion = aportado −
 * recibido: el primero debe 3.900,00 y los otros dos tienen 2.000,00 a favor cada uno: se devuelven 4.000,00, se cobran
 * 3.900,00 y 100,00 + 3.900,00 cubren exactamente los 4.000,00. REDONDEO: el reparto es por participante y exacto, no hay
 * division y por tanto no hay residuo que asignar.
 */
class DisolucionConCifrasRealesResilienciaTest extends BaseDeGarantia {

    private DependidoDeEnsayo aportes;
    private DependidoDeEnsayo entregas;
    private DependidoDeEnsayo mayor;

    @AfterEach
    void limpiar() {
        for (var d : new DependidoDeEnsayo[] {aportes, entregas, mayor}) {
            if (d != null) {
                d.close();
            }
        }
        aportes = null;
        entregas = null;
        mayor = null;
        fixtura.limpiar();
    }

    private record Armado(CU67DisolverConCifrasDeSusDuenos cu, UUID grupo, List<UUID> participantes) {}

    private Armado armar(String masa) {
        UUID usuario = fixtura.usuario();
        var escenario = fixtura.escenario(usuario);
        var ps = new java.util.ArrayList<UUID>(List.of(escenario.participanteId()));
        ps.add(fixtura.otroParticipante(escenario.grupoId()));
        ps.add(fixtura.otroParticipante(escenario.grupoId()));
        String g = escenario.grupoId().toString();
        aportes = new DependidoDeEnsayo()
                .responder(
                        200,
                        "{\"grupoId\":\"" + g + "\",\"porMoneda\":[{\"moneda\":\"BOB\",\"total\":\"6000.00\","
                                + "\"porParticipante\":[" + fila(ps.get(0), "aportado", "2000.00") + ","
                                + fila(ps.get(1), "aportado", "2000.00") + "," + fila(ps.get(2), "aportado", "2000.00")
                                + "]}]}");
        entregas = new DependidoDeEnsayo()
                .responder(
                        200,
                        "{\"grupoId\":\"" + g + "\",\"porMoneda\":[{\"moneda\":\"BOB\",\"total\":\"5900.00\","
                                + "\"porParticipante\":[" + fila(ps.get(0), "recibido", "5900.00") + "]}]}");
        mayor = new DependidoDeEnsayo()
                .responder(
                        200,
                        "{\"grupoId\":\"" + g + "\",\"porMoneda\":[{\"moneda\":\"BOB\",\"masa\":\"" + masa + "\"}]}");
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(300);
        fabrica.setReadTimeout(300);
        var adaptador = new CifrasDeLosDuenosPorHttp(
                RestClient.builder().requestFactory(fabrica),
                aportes.urlBase(),
                entregas.urlBase(),
                mayor.urlBase(),
                new ConfiguracionDeCircuito(10, 50, Duration.ofMillis(400), 3),
                CredencialDeServicio.fija("token-de-servicio-garantia"));
        var beans = new StaticListableBeanFactory();
        beans.addBean("duenos", adaptador);
        var cu = new CU67DisolverConCifrasDeSusDuenos(
                disolucionCU, beans.getBeanProvider(bo.aportaya.garantia.dominio.puertos.CifrasDeLosDuenos.class));
        return new Armado(cu, escenario.grupoId(), ps);
    }

    private static String fila(UUID participante, String campo, String monto) {
        return "{\"participanteId\":\"" + participante + "\",\"" + campo + "\":\"" + monto + "\"}";
    }

    private int disolucionesDe(UUID grupo) {
        return contar("SELECT count(*)::int FROM garantia.disolucion_anticipada WHERE grupo_id = ?", grupo);
    }

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    @Test
    @DisplayName(
            "correcto · con las cifras de sus tres duenos se reparte: devuelve 4.000, cobra 3.900 y cuadra con la masa")
    void correcto() {
        var a = armar("100.00");

        var salida = transaccion.execute(t -> a.cu().iniciar(
                        a.grupo(), "MORA_GENERALIZADA", "Tres cupos en mora sostenida", contextoDe(fixtura.usuario())));

        assertThat(salida.esNueva()).isTrue();
        assertThat(salida.masaARepartir()).isEqualByComparingTo(bob("100.00"));
        assertThat(salida.totalADevolver()).isEqualByComparingTo(bob("4000.00"));
        assertThat(salida.totalACobrar()).isEqualByComparingTo(bob("3900.00"));
        assertThat(salida.liquidaciones()).hasSize(3);
        var primero = salida.liquidaciones().stream()
                .filter(l -> l.participanteId().equals(a.participantes().get(0)))
                .findFirst()
                .orElseThrow();
        assertThat(primero.aCobrarle()).isEqualByComparingTo(bob("3900.00"));
        assertThat(primero.recibido()).isEqualByComparingTo(bob("5900.00"));
        assertThat(disolucionesDe(a.grupo())).isEqualTo(1);
        // cada dueno se pregunto UNA vez, con su propia ruta (tres saltos, ninguno encadenado)
        assertThat(aportes.peticionesRecibidas()).isEqualTo(1);
        assertThat(entregas.peticionesRecibidas()).isEqualTo(1);
        assertThat(mayor.peticionesRecibidas()).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "idempotencia · la misma disolucion dos veces: el segundo intento es 200 YA_INICIADA con el MISMO id y no duplica")
    void idempotente() {
        var a = armar("100.00");
        var ctx = contextoDe(fixtura.usuario());

        var primera = transaccion.execute(t -> a.cu().iniciar(a.grupo(), "MORA_GENERALIZADA", "Mora sostenida", ctx));
        var segunda = transaccion.execute(t -> a.cu().iniciar(a.grupo(), "MORA_GENERALIZADA", "Mora sostenida", ctx));

        assertThat(primera.esNueva()).isTrue();
        assertThat(segunda.esNueva()).isFalse();
        assertThat(segunda.estado()).isEqualTo("YA_INICIADA");
        assertThat(segunda.disolucionId()).isEqualTo(primera.disolucionId());
        assertThat(disolucionesDe(a.grupo()))
                .as("una sola disolucion por grupo")
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.evento_dominio WHERE tipo = 'garantia.disolucion_calculada'"
                                + " AND agregado_id = ?",
                        primera.disolucionId()))
                .as("un solo evento en el outbox")
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "limite · una masa que no alcanza para lo que se debe devolver NO disuelve (AP-CU67-03) y no guarda nada")
    void masaInsuficiente() {
        var a = armar("50.00"); // 4.000 a devolver > 50 + 3.900 por cobrar

        assertThatThrownBy(() -> transaccion.execute(t -> a.cu().iniciar(
                                a.grupo(), "MORA_GENERALIZADA", "Mora sostenida", contextoDe(fixtura.usuario()))))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("no cuadra");
        assertThat(disolucionesDe(a.grupo())).isZero();
    }

    @Test
    @DisplayName(
            "invalido · con CADA dueno caido (aportes, entregas o el mayor) responde 503 reintentable y no guarda nada")
    void cadaDuenoCaido() {
        for (int caido = 0; caido < 3; caido++) {
            var a = armar("100.00");
            new DependidoDeEnsayo[] {aportes, entregas, mayor}[caido].caer();

            assertThatThrownBy(() -> transaccion.execute(t -> a.cu().iniciar(
                                    a.grupo(),
                                    "MORA_GENERALIZADA",
                                    "Con un dueno caido",
                                    contextoDe(fixtura.usuario()))))
                    .as("dueno %s caido", caido)
                    .isInstanceOf(ServicioNoDisponible.class);
            assertThat(disolucionesDe(a.grupo())).as("dueno %s caido", caido).isZero();

            // al volver el dueno, el MISMO pedido se reintenta y disuelve (la lectura es reintentable)
            new DependidoDeEnsayo[] {aportes, entregas, mayor}[caido].levantar();
            var reintento = transaccion.execute(t -> a.cu().iniciar(
                            a.grupo(), "MORA_GENERALIZADA", "Con un dueno caido", contextoDe(fixtura.usuario())));
            assertThat(reintento.esNueva()).isTrue();
            limpiar();
        }
    }
}
