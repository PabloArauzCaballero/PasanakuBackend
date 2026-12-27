package bo.aportaya.transparencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.transparencia.aplicacion.OtorgarGrupoPerfecto;
import bo.aportaya.transparencia.aplicacion.OtorgarGrupoPerfectoAlCerrarseElCiclo;
import bo.aportaya.transparencia.aplicacion.OtorgarGrupoPerfectoAlCerrarseElCiclo.CicloCerrado;
import bo.aportaya.transparencia.aplicacion.OtorgarGrupoPerfectoAlCerrarseElCiclo.Salida;
import bo.aportaya.transparencia.dominio.RachaDePuntualidad.Periodo;
import bo.aportaya.transparencia.dominio.puertos.PeriodosDelCiclo;
import bo.aportaya.transparencia.dominio.puertos.PeriodosDelCiclo.Ciclo;
import bo.aportaya.transparencia.infraestructura.LogroDeGrupoRepositorio;
import bo.aportaya.transparencia.infraestructura.LogroPendienteRepositorio;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * H3.S7.M3 · el consumidor de {@code grupos.ciclo_cerrado} contra PostgreSQL real: la marca de mensaje consumido
 * ({@code evento_consumido}) y el logro van en la misma transaccion, con un DOBLE declarado de {@link PeriodosDelCiclo}
 * (los duenos reales son aportes y garantia). Correcto, limite e invalido; el mismo mensaje dos veces no otorga dos veces.
 */
class GrupoPerfectoAlCerrarseElCicloResilienciaTest extends BaseDeTransparencia {

    private OtorgarGrupoPerfectoAlCerrarseElCiclo con(PeriodosDelCiclo doble) {
        var fabrica = new StaticListableBeanFactory();
        if (doble != null) {
            fabrica.addBean("periodos", doble);
        }
        var otorgar = new OtorgarGrupoPerfecto(
                new Datos(dsl),
                new LogroDeGrupoRepositorio(),
                new Outbox("transparencia"),
                Reloj.delSistema(),
                fabrica.getBeanProvider(PeriodosDelCiclo.class),
                3);
        return new OtorgarGrupoPerfectoAlCerrarseElCiclo(
                new Datos(dsl), otorgar, new LogroPendienteRepositorio(), Reloj.delSistema());
    }

    private static Map<UUID, List<Periodo>> personas(int cuantas) {
        Map<UUID, List<Periodo>> m = new HashMap<>();
        for (int i = 0; i < cuantas; i++) {
            m.put(UUID.randomUUID(), List.of(Periodo.PUNTUAL, Periodo.PUNTUAL));
        }
        return m;
    }

    private Salida procesar(OtorgarGrupoPerfectoAlCerrarseElCiclo cu, CicloCerrado e) {
        return transaccion.execute(t -> cu.procesar(e));
    }

    private static CicloCerrado aviso(UUID grupo, int ciclo) {
        return new CicloCerrado(UUID.randomUUID(), UUID.randomUUID(), grupo, ciclo);
    }

    private int logros(UUID grupo) {
        return contar("SELECT count(*)::int FROM transparencia.logro_de_grupo WHERE grupo_id = ?", grupo);
    }

    private int marcas(UUID evento) {
        return contar("SELECT count(*)::int FROM transparencia.evento_consumido WHERE id_evento = ?", evento);
    }

    @Test
    @DisplayName("correcto: el ciclo cerrado otorga el logro; el MISMO mensaje otra vez es DUPLICADO y otro mensaje "
            + "del mismo ciclo no lo otorga dos veces (UNIQUE)")
    void correcto() {
        UUID grupo = fixtura.grupo();
        var cu = con((g, c) -> Optional.of(new Ciclo(true, personas(4))));
        var primero = aviso(grupo, 1);

        assertThat(procesar(cu, primero)).isEqualTo(Salida.OTORGADO);
        assertThat(procesar(cu, primero)).isEqualTo(Salida.DUPLICADO);
        assertThat(procesar(cu, aviso(grupo, 1))).isEqualTo(Salida.YA_OTORGADO);

        assertThat(logros(grupo)).isEqualTo(1);
        assertThat(marcas(primero.eventoId())).isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM transparencia.evento_dominio WHERE tipo = 'transparencia.grupo_perfecto_otorgado' AND payload->>'grupoId' = ?",
                        grupo.toString()))
                .isEqualTo(1);
        // Mitad PRODUCTORA del pacto transparencia-garantia-grupo-perfecto-otorgado: mismas claves, mismos valores.
        var pacto = pacto();
        var carga = cargaDelEvento(grupo);
        var claves = new java.util.TreeSet<String>();
        carga.fieldNames().forEachRemaining(claves::add);
        var esperadas = new java.util.TreeSet<String>();
        pacto.get("campos").fieldNames().forEachRemaining(esperadas::add);
        assertThat(claves).isEqualTo(esperadas);
        assertThat(carga.get("grupoId").asText()).isEqualTo(grupo.toString());
        assertThat(carga.get("ciclo").asText()).isEqualTo("1");
    }

    private com.fasterxml.jackson.databind.JsonNode cargaDelEvento(UUID grupo) {
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper()
                    .readTree(dslFixtura
                            .fetchOne(
                                    "SELECT payload::text FROM transparencia.evento_dominio WHERE tipo = 'transparencia.grupo_perfecto_otorgado' AND payload->>'grupoId' = ?",
                                    grupo.toString())
                            .get(0, String.class));
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static com.fasterxml.jackson.databind.JsonNode pacto() {
        String archivo = "contratos/pactos/transparencia-garantia-grupo-perfecto-otorgado.json";
        java.nio.file.Path p = java.nio.file.Path.of("").toAbsolutePath();
        while (p != null && !java.nio.file.Files.isRegularFile(p.resolve(archivo))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper()
                    .readTree(java.nio.file.Files.readString(p.resolve(archivo)));
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    @DisplayName("limite: un ciclo que no corresponde (atraso firme) se marca consumido y no otorga; con expedientes "
            + "en proceso queda anotado como pendiente una sola vez, sin logro y sin gastar reintentos")
    void limite() {
        UUID grupo = fixtura.grupo();
        var firme = personas(4);
        firme.put(UUID.randomUUID(), List.of(Periodo.ATRASO_FIRME));
        var noCorresponde = aviso(grupo, 1);
        assertThat(procesar(con((g, c) -> Optional.of(new Ciclo(true, firme))), noCorresponde))
                .isEqualTo(Salida.NO_CORRESPONDE);
        assertThat(marcas(noCorresponde.eventoId())).isEqualTo(1);

        var enProceso = personas(4);
        enProceso.put(UUID.randomUUID(), List.of(Periodo.ATRASO_EN_PROCESO));
        var espera = aviso(grupo, 2);
        var conDescargoAbierto = con((g, c) -> Optional.of(new Ciclo(true, enProceso)));
        assertThat(procesar(conDescargoAbierto, espera)).isEqualTo(Salida.PENDIENTE);
        assertThat(procesar(conDescargoAbierto, espera)).isEqualTo(Salida.DUPLICADO);
        assertThat(procesar(conDescargoAbierto, aviso(grupo, 2))).isEqualTo(Salida.PENDIENTE);

        assertThat(marcas(espera.eventoId())).isEqualTo(1);
        assertThat(logros(grupo)).isZero();
        assertThat(contar(
                        "SELECT count(*)::int FROM transparencia.logro_pendiente WHERE grupo_id = ? AND estado = 'PENDIENTE'",
                        grupo))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("invalido: si el dueno de los periodos no responde no queda marca ni logro y el mensaje se reintenta")
    void invalido() {
        UUID grupo = fixtura.grupo();
        var e = aviso(grupo, 1);
        PeriodosDelCiclo seCayo = (g, c) -> {
            throw new IllegalStateException("timeout");
        };

        assertThatThrownBy(() -> procesar(con(seCayo), e)).isInstanceOf(ServicioNoDisponible.class);
        assertThatThrownBy(() -> procesar(con((g, c) -> Optional.empty()), e)).isInstanceOf(ServicioNoDisponible.class);
        assertThatThrownBy(() -> procesar(con(null), e)).isInstanceOf(ServicioNoDisponible.class);

        assertThat(marcas(e.eventoId())).isZero();
        assertThat(logros(grupo)).isZero();
    }
}
