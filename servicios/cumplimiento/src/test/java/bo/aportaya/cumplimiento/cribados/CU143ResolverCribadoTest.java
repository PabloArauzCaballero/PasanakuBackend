package bo.aportaya.cumplimiento.cribados;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.cribados.aplicacion.CU143ResolverCribado;
import bo.aportaya.cumplimiento.cribados.dominio.FichaDeCribado;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * MKT Ola 2 · CU-143 (L3.H2.M2): resolver un cribado (R-UIF-14 en la escritura, outbox, bitacora) contra PostgreSQL REAL.
 */
class CU143ResolverCribadoTest extends BaseDeCribados {
    // ---- resolver (R-UIF-14)

    @Test
    @DisplayName(
            "Dada una coincidencia potencial · Cuando el oficial la descarta · Entonces DESCARTADA con quien y cuando, y UN evento cribado_resuelto sin el fundamento")
    void resolverUnaVez() {
        FichaDeCribado ficha = coincidencia();
        UUID oficial = usuario();
        FichaDeCribado resuelto =
                resolverCon(ficha.cribadoId(), "DESCARTADA", oficial).orElseThrow();
        assertThat(resuelto.resultado()).isEqualTo("DESCARTADA");
        assertThat(resuelto.resueltoEn()).isNotNull();
        UUID quien = dslFixtura
                .fetchOne("SELECT resuelto_por FROM cumplimiento.cribado_contraparte WHERE id = ?", ficha.cribadoId())
                .get(0, UUID.class);
        assertThat(quien).isEqualTo(oficial);
        assertThat(eventosResueltos(ficha.cribadoId())).isEqualTo(1);
        String carga = dslFixtura
                .fetchOne(
                        "SELECT payload::text FROM cumplimiento.evento_dominio WHERE tipo = 'cumplimiento.cribado_resuelto' AND agregado_id = ?",
                        ficha.cribadoId())
                .get(0, String.class);
        assertThat(carga)
                .contains(ficha.referenciaId().toString())
                .contains("DESCARTADA")
                .doesNotContain("homonimo");
    }

    @Test
    @DisplayName(
            "Dada una coincidencia ya resuelta · Cuando se resuelve otra vez · Entonces 409 AP-CU143-10 y sigue un solo evento")
    void segundaResolucion() {
        FichaDeCribado ficha = coincidencia();
        UUID oficial = usuario();
        resolverCon(ficha.cribadoId(), "CONFIRMADA", oficial);
        assertThatThrownBy(() -> resolverCon(ficha.cribadoId(), "DESCARTADA", oficial))
                .isInstanceOf(CU143ResolverCribado.Conflicto.class)
                .extracting(e -> ((CU143ResolverCribado.Conflicto) e).codigo().valor())
                .isEqualTo("AP-CU143-10");
        assertThat(leer(ficha.cribadoId()))
                .get()
                .extracting(FichaDeCribado::resultado)
                .isEqualTo("CONFIRMADA");
        assertThat(eventosResueltos(ficha.cribadoId())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dados dos oficiales SIMULTANEOS sobre la misma coincidencia · Entonces gana uno, el otro 409 y hay un solo evento")
    void dosOficialesALaVez() throws Exception {
        FichaDeCribado ficha = coincidencia();
        UUID uno = usuario();
        UUID otro = usuario();
        CountDownLatch largada = new CountDownLatch(1);
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        int exitos = 0;
        int conflictos = 0;
        try {
            List<Future<String>> resultados = new ArrayList<>();
            for (UUID oficial : List.of(uno, otro)) {
                resultados.add(hilos.submit(() -> {
                    largada.await();
                    try {
                        resolverCon(ficha.cribadoId(), "DESCARTADA", oficial);
                        return "OK";
                    } catch (CU143ResolverCribado.Conflicto e) {
                        return e.codigo().valor();
                    }
                }));
            }
            largada.countDown();
            for (Future<String> r : resultados) {
                if ("OK".equals(r.get())) {
                    exitos++;
                } else if ("AP-CU143-10".equals(r.get())) {
                    conflictos++;
                }
            }
        } finally {
            hilos.shutdownNow();
        }
        assertThat(exitos).isEqualTo(1);
        assertThat(conflictos).isEqualTo(1);
        assertThat(eventosResueltos(ficha.cribadoId())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un cribado SIN_COINCIDENCIA · Cuando el oficial lo quiere resolver · Entonces 409 AP-CU143-11 y nada cambia")
    void nadaQueResolver() {
        FichaDeCribado ficha = cribarCon(UUID.randomUUID(), UUID.randomUUID(), "Panaderia Limpia SRL", null);
        assertThatThrownBy(() -> resolverCon(ficha.cribadoId(), "DESCARTADA", usuario()))
                .isInstanceOf(CU143ResolverCribado.Conflicto.class)
                .extracting(e -> ((CU143ResolverCribado.Conflicto) e).codigo().valor())
                .isEqualTo("AP-CU143-11");
        assertThat(eventosResueltos(ficha.cribadoId())).isZero();
    }

    @Test
    @DisplayName("Dado un cribado inexistente · Cuando el oficial lo resuelve · Entonces vacio (404) y ningun evento")
    void resolverInexistente() {
        UUID inexistente = UUID.randomUUID();
        assertThat(resolverCon(inexistente, "DESCARTADA", usuario())).isEmpty();
        assertThat(eventosResueltos(inexistente)).isZero();
    }

    @Test
    @DisplayName("Dada una decision fuera del contrato · Entonces se rechaza antes de escribir")
    void decisionInvalida() {
        FichaDeCribado ficha = coincidencia();
        assertThatThrownBy(() -> resolverCon(ficha.cribadoId(), "SIN_COINCIDENCIA", usuario()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(leer(ficha.cribadoId()))
                .get()
                .extracting(FichaDeCribado::resultado)
                .isEqualTo("COINCIDENCIA_POTENCIAL");
    }

    @Test
    @DisplayName("R-UIF-14 en la base: un UPDATE directo a CONFIRMADA sin quien ni cuando lo rechaza la restriccion")
    void restriccionEnLaBase() {
        FichaDeCribado ficha = coincidencia();
        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE cumplimiento.cribado_contraparte SET resultado = 'CONFIRMADA' WHERE id = ?",
                        ficha.cribadoId()))
                .hasMessageContaining("ck_cribado_contraparte_resuelto");
    }

    // ---- R0: rastro del fundamento (H1), reintento (H8) y lectura (H14)

    @Test
    @DisplayName(
            "R0-H1 · Dada una resolucion con fundamento · Entonces queda UNA fila en comun.bitacora_evento con el oficial, la correlacion y el fundamento")
    void fundamentoEnLaBitacora() {
        FichaDeCribado ficha = coincidencia();
        UUID oficial = usuario();
        String marca = "homonimo R0FUNDAMENTO" + UUID.randomUUID();
        // Un documento escrito en el fundamento no llega a la bitacora, que leen cargos de fuera de Cumplimiento.
        resolverCon(ficha.cribadoId(), "DESCARTADA", marca + " CI 1234567", oficial)
                .orElseThrow();
        var fila = dslFixtura.fetchOne(
                """
                SELECT actor_usuario_id, actor_rol, origen, valor_nuevo->>'fundamento' AS fundamento,
                       valor_nuevo->>'resultado' AS resultado, correlation_id
                  FROM comun.bitacora_evento
                 WHERE entidad = 'cribado_contraparte' AND entidad_id = ? AND accion = 'CAMBIO_ESTADO'
                """,
                ficha.cribadoId());
        assertThat(fila).isNotNull();
        assertThat(fila.get("actor_usuario_id", UUID.class)).isEqualTo(oficial);
        assertThat(fila.get("actor_rol", String.class)).isEqualTo("BACKOFFICE");
        assertThat(fila.get("origen", String.class)).isEqualTo("PANEL_ADMIN");
        assertThat(fila.get("fundamento", String.class)).isEqualTo(marca + " CI •••");
        assertThat(fila.get("resultado", String.class)).isEqualTo("DESCARTADA");
        assertThat(fila.get("correlation_id", UUID.class)).isNotNull();
        assertThat(bitacora(ficha.cribadoId(), "CAMBIO_ESTADO")).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "R0-H8 · Dado el MISMO pedido repetido (mismo oficial, misma decision) · Entonces vuelve la ficha, un solo evento y una sola entrada de resolucion")
    void reintentoDelMismoPedido() {
        FichaDeCribado ficha = coincidencia();
        UUID oficial = usuario();
        FichaDeCribado primera =
                resolverCon(ficha.cribadoId(), "DESCARTADA", oficial).orElseThrow();
        FichaDeCribado repetida =
                resolverCon(ficha.cribadoId(), "DESCARTADA", oficial).orElseThrow();
        assertThat(repetida).isEqualTo(primera);
        assertThat(eventosResueltos(ficha.cribadoId())).isEqualTo(1);
        assertThat(bitacora(ficha.cribadoId(), "CAMBIO_ESTADO")).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "R0-H8 · Dada una coincidencia resuelta por un oficial · Cuando OTRO oficial pide la misma decision · Entonces 409 AP-CU143-10")
    void otroOficialMismaDecision() {
        FichaDeCribado ficha = coincidencia();
        resolverCon(ficha.cribadoId(), "DESCARTADA", usuario());
        UUID otro = usuario();
        assertThatThrownBy(() -> resolverCon(ficha.cribadoId(), "DESCARTADA", otro))
                .isInstanceOf(CU143ResolverCribado.Conflicto.class)
                .extracting(e -> ((CU143ResolverCribado.Conflicto) e).codigo().valor())
                .isEqualTo("AP-CU143-10");
    }

    @Test
    @DisplayName(
            "R0-H14 · Dado un cribado · Cuando se consulta · Entonces queda un ACCESO_DATOS en la bitacora; uno inexistente no deja nada")
    void lecturaConRastro() {
        FichaDeCribado ficha = coincidencia();
        assertThat(bitacora(ficha.cribadoId(), "ACCESO_DATOS")).isZero();
        leer(ficha.cribadoId());
        leer(ficha.cribadoId());
        assertThat(bitacora(ficha.cribadoId(), "ACCESO_DATOS")).isEqualTo(2);
        UUID inexistente = UUID.randomUUID();
        leer(inexistente);
        assertThat(bitacora(inexistente, "ACCESO_DATOS")).isZero();
    }
}
