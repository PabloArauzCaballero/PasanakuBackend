package bo.aportaya.transparencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.transparencia.aplicacion.CU72SellarAlRecaudarseElPeriodo;
import bo.aportaya.transparencia.aplicacion.CU72SellarAlRecaudarseElPeriodo.PeriodoRecaudado;
import bo.aportaya.transparencia.aplicacion.CU72SellarAlRecaudarseElPeriodo.Resultado;
import bo.aportaya.transparencia.aplicacion.CU72SellarDesdeElMayor;
import bo.aportaya.transparencia.consumo.ConsumidorDePeriodoRecaudadoKafka;
import bo.aportaya.transparencia.dominio.puertos.HechosDelMayor;
import bo.aportaya.transparencia.infraestructura.CadenaRepositorio;
import bo.aportaya.transparencia.infraestructura.clientes.ConfiguracionDeCircuito;
import bo.aportaya.transparencia.infraestructura.clientes.HechosDelMayorPorHttp;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * F1.L5.M22 (l3l5 H1.S2.M13) · un periodo recaudado queda sellado SIN que nadie llame: el caso de uso REAL, el adaptador
 * HTTP REAL y PostgreSQL real, contra servidores HTTP de verdad que emiten la forma de los pactos del mayor y de aportes.
 * El evento se entrega directo al caso de uso; Kafka NO esta en la prueba (el borde se prueba aparte: lectura del sobre).
 *
 * <p>Tres niveles: correcto (sella, y la ventana del segundo periodo empieza donde termino la del primero), limite (el
 * mismo periodo avisado dos veces con otro event_id sella una vez; un evento fuera de orden no abre ventana; un periodo
 * sin hechos no sella y no se marca consumido), invalido (el dueño de los hechos APAGADO: 503, ni bloque ni marca; vuelve
 * y el mismo evento sella; un sobre ilegible se rechaza).
 */
class SelloAlRecaudarseElPeriodoResilienciaTest extends BaseDeTransparencia {

    private static final OffsetDateTime T0 =
            OffsetDateTime.now(ZoneOffset.UTC).withNano(0).minusDays(10);

    private HttpServer mayor;
    private HttpServer aportes;
    private final AtomicInteger asientos = new AtomicInteger(2);

    @AfterEach
    void apagar() {
        if (mayor != null) {
            mayor.stop(0);
        }
        if (aportes != null) {
            aportes.stop(0);
        }
    }

    private static String param(String consulta, String nombre) {
        for (String par : URLDecoder.decode(consulta, StandardCharsets.UTF_8).split("&")) {
            if (par.startsWith(nombre + "=")) {
                return par.substring(nombre.length() + 1);
            }
        }
        throw new IllegalStateException("falta " + nombre);
    }

    private static HttpServer servir(String prefijo, java.util.function.BiFunction<String, String, String> cuerpo)
            throws IOException {
        var servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext(prefijo, intercambio -> {
            String grupo = intercambio.getRequestURI().getPath().split("/")[3];
            byte[] bytes = cuerpo.apply(grupo, intercambio.getRequestURI().getRawQuery())
                    .getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", "application/json");
            intercambio.sendResponseHeaders(200, bytes.length);
            intercambio.getResponseBody().write(bytes);
            intercambio.close();
        });
        servidor.start();
        return servidor;
    }

    private CU72SellarAlRecaudarseElPeriodo conDuenos() throws IOException {
        mayor = servir("/contabilidad/grupos/", (grupo, consulta) -> {
            var hechos = new StringBuilder();
            for (int i = 0; i < asientos.get(); i++) {
                if (i > 0) {
                    hechos.append(',');
                }
                hechos.append(
                        """
                        {"tipoEntidad":"PAGO","entidadId":"%s","ocurridoEn":"%s",
                         "campos":{"numero":"%d","asientoId":"%s","estado":"CONFIRMADO",
                                   "debe.BOB":"500.00","haber.BOB":"500.00"}}"""
                                .formatted(UUID.randomUUID(), T0.plusHours(i + 1), i + 1, UUID.randomUUID()));
            }
            return "{\"grupoId\":\"%s\",\"desde\":\"%s\",\"hasta\":\"%s\",\"hechos\":[%s]}"
                    .formatted(grupo, param(consulta, "desde"), param(consulta, "hasta"), hechos);
        });
        aportes = servir(
                "/aportes/grupos/",
                (grupo, consulta) -> "{\"grupoId\":\"%s\",\"desde\":\"%s\",\"hasta\":\"%s\",\"abiertas\":0}"
                        .formatted(grupo, param(consulta, "desde"), param(consulta, "hasta")));
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(500);
        fabrica.setReadTimeout(1500);
        var adaptador = new HechosDelMayorPorHttp(
                RestClient.builder().requestFactory(fabrica),
                "http://127.0.0.1:" + mayor.getAddress().getPort(),
                "http://127.0.0.1:" + aportes.getAddress().getPort(),
                ConfiguracionDeCircuito.porOmision(),
                CredencialDeServicio.fija("token-de-servicio-transparencia"));
        var beans = new StaticListableBeanFactory();
        beans.addBean("mayor", adaptador);
        var desdeElMayor = new CU72SellarDesdeElMayor(bloqueCU, beans.getBeanProvider(HechosDelMayor.class));
        return new CU72SellarAlRecaudarseElPeriodo(new Datos(dsl), new CadenaRepositorio(), desdeElMayor);
    }

    private static PeriodoRecaudado aviso(UUID grupo, UUID periodo, String motivo, OffsetDateTime ocurridoEn) {
        return new PeriodoRecaudado(UUID.randomUUID(), UUID.randomUUID(), periodo, grupo, motivo, ocurridoEn);
    }

    private int bloquesDe(UUID grupo) {
        return contar("SELECT count(*)::int FROM transparencia.bloque_transparencia WHERE grupo_id = ?", grupo);
    }

    private int marcasDe(UUID periodo) {
        return contar("SELECT count(*)::int FROM transparencia.evento_consumido WHERE id_evento = ?", periodo);
    }

    private OffsetDateTime desdeDelBloque(UUID grupo, int posicion) {
        return dsl.fetch(
                        "SELECT periodo_cubierto_desde FROM transparencia.bloque_transparencia"
                                + " WHERE grupo_id = ? ORDER BY numero_bloque",
                        grupo)
                .get(posicion)
                .get(0, OffsetDateTime.class);
    }

    private OffsetDateTime hastaDelBloque(UUID grupo, int posicion) {
        return dsl.fetch(
                        "SELECT periodo_cubierto_hasta FROM transparencia.bloque_transparencia"
                                + " WHERE grupo_id = ? ORDER BY numero_bloque",
                        grupo)
                .get(posicion)
                .get(0, OffsetDateTime.class);
    }

    @Test
    @DisplayName("correcto · el periodo recaudado se sella solo y el siguiente empieza donde terminó el anterior")
    void correcto() throws Exception {
        UUID grupo = fixtura.grupo();
        var cu = conDuenos();

        var primero =
                transaccion.execute(t -> cu.procesar(aviso(grupo, UUID.randomUUID(), "COMPLETO", T0.plusDays(1))));
        var segundo =
                transaccion.execute(t -> cu.procesar(aviso(grupo, UUID.randomUUID(), "COMPLETO", T0.plusDays(2))));

        assertThat(primero.resultado()).isEqualTo(Resultado.SELLADO);
        assertThat(segundo.resultado()).isEqualTo(Resultado.SELLADO);
        assertThat(bloquesDe(grupo)).isEqualTo(2);
        assertThat(desdeDelBloque(grupo, 1).toInstant())
                .isEqualTo(hastaDelBloque(grupo, 0).toInstant());
        assertThat(hastaDelBloque(grupo, 0).toInstant())
                .isEqualTo(T0.plusDays(1).toInstant());
    }

    @Test
    @DisplayName(
            "límite · el mismo periodo con otro event_id (GRACIA_VENCIDA tras COMPLETO) sella una vez; fuera de orden no abre ventana; sin hechos no sella ni marca")
    void limite() throws Exception {
        UUID grupo = fixtura.grupo();
        UUID periodo = UUID.randomUUID();
        var cu = conDuenos();

        var a = transaccion.execute(t -> cu.procesar(aviso(grupo, periodo, "COMPLETO", T0.plusDays(3))));
        var b = transaccion.execute(t -> cu.procesar(aviso(grupo, periodo, "GRACIA_VENCIDA", T0.plusDays(4))));
        assertThat(a.resultado()).isEqualTo(Resultado.SELLADO);
        assertThat(b.resultado()).isEqualTo(Resultado.DUPLICADO);
        assertThat(bloquesDe(grupo)).as("el segundo aviso no abrio otro bloque").isEqualTo(1);
        assertThat(marcasDe(periodo)).isEqualTo(1);

        UUID anterior = UUID.randomUUID();
        var viejo = transaccion.execute(t -> cu.procesar(aviso(grupo, anterior, "COMPLETO", T0.plusDays(2))));
        assertThat(viejo.resultado()).isEqualTo(Resultado.YA_CUBIERTO);
        assertThat(bloquesDe(grupo)).isEqualTo(1);

        UUID vacio = UUID.randomUUID();
        asientos.set(0);
        assertThatThrownBy(() -> transaccion.execute(t -> cu.procesar(aviso(grupo, vacio, "COMPLETO", T0.plusDays(6)))))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("bloque vacio");
        assertThat(marcasDe(vacio))
                .as("un rechazo no marca el evento como consumido")
                .isZero();
        assertThat(bloquesDe(grupo)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "inválido · el dueño de los hechos apagado: 503, ni bloque ni marca; al volver, el mismo evento sella; un sobre ilegible se rechaza")
    void invalido() throws Exception {
        UUID grupo = fixtura.grupo();
        UUID periodo = UUID.randomUUID();
        var evento = aviso(grupo, periodo, "COMPLETO", T0.plusDays(5));
        var cu = conDuenos();
        mayor.stop(0);

        assertThatThrownBy(() -> transaccion.execute(t -> cu.procesar(evento)))
                .isInstanceOf(ServicioNoDisponible.class);
        assertThat(bloquesDe(grupo)).isZero();
        assertThat(marcasDe(periodo))
                .as("la marca se deshizo con la transaccion")
                .isZero();

        apagar();
        var recuperado = conDuenos();
        var reintento = transaccion.execute(t -> recuperado.procesar(evento));
        assertThat(reintento.resultado()).isEqualTo(Resultado.SELLADO);
        assertThat(bloquesDe(grupo)).isEqualTo(1);

        var sinCabecera = new ConsumerRecord<>("aportaya.aportes.periodo_recaudado", 0, 0L, periodo.toString(), "{}");
        assertThatThrownBy(() -> ConsumidorDePeriodoRecaudadoKafka.leer(sinCabecera))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no se puede leer");
    }
}
