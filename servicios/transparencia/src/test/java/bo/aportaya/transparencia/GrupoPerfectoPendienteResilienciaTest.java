package bo.aportaya.transparencia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.transparencia.aplicacion.OtorgarGrupoPerfecto;
import bo.aportaya.transparencia.aplicacion.OtorgarGrupoPerfectoAlCerrarseElCiclo;
import bo.aportaya.transparencia.aplicacion.OtorgarGrupoPerfectoAlCerrarseElCiclo.CicloCerrado;
import bo.aportaya.transparencia.aplicacion.OtorgarGrupoPerfectoAlCerrarseElCiclo.Salida;
import bo.aportaya.transparencia.aplicacion.RevisarGruposPerfectosPendientes;
import bo.aportaya.transparencia.dominio.RachaDePuntualidad.Periodo;
import bo.aportaya.transparencia.dominio.puertos.PeriodosDelCiclo;
import bo.aportaya.transparencia.infraestructura.LogroDeGrupoRepositorio;
import bo.aportaya.transparencia.infraestructura.LogroPendienteRepositorio;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * Un grupo que cerro su ciclo con un expediente de atraso abierto espera, y se resuelve solo cuando el expediente se
 * cierra. Contra PostgreSQL real, con un DOBLE declarado de {@link PeriodosDelCiclo}: los duenos reales son aportes y
 * garantia, y su contrato lo fijan sus pactos.
 */
class GrupoPerfectoPendienteResilienciaTest extends BaseDeTransparencia {

    private final Map<UUID, Periodo> atrasoDe = new HashMap<>();
    private final Map<UUID, RuntimeException> seCaeCon = new HashMap<>();

    /** Cada prueba mide solo lo suyo: lo que otra dejo pendiente en la misma base se aparta. */
    @BeforeEach
    void sinOtrasPendientes() {
        dslFixtura.execute(
                "UPDATE transparencia.logro_pendiente SET estado = 'NO_CORRESPONDE', resuelto_en = now() WHERE estado = 'PENDIENTE'");
    }

    private Optional<PeriodosDelCiclo.Ciclo> periodos(UUID grupo, int ciclo) {
        if (seCaeCon.containsKey(grupo)) {
            throw seCaeCon.get(grupo);
        }
        Map<UUID, List<Periodo>> personas = new HashMap<>();
        for (int i = 0; i < 3; i++) {
            personas.put(UUID.randomUUID(), List.of(Periodo.PUNTUAL));
        }
        personas.put(UUID.randomUUID(), List.of(Periodo.PUNTUAL, atrasoDe.get(grupo)));
        return Optional.of(new PeriodosDelCiclo.Ciclo(true, personas));
    }

    private OtorgarGrupoPerfecto otorgar() {
        var fabrica = new StaticListableBeanFactory();
        fabrica.addBean("periodos", (PeriodosDelCiclo) this::periodos);
        return new OtorgarGrupoPerfecto(
                new Datos(dsl),
                new LogroDeGrupoRepositorio(),
                new Outbox("transparencia"),
                Reloj.delSistema(),
                fabrica.getBeanProvider(PeriodosDelCiclo.class),
                3);
    }

    private RevisarGruposPerfectosPendientes.Vuelta revisar() {
        return new RevisarGruposPerfectosPendientes(
                        new Datos(dsl), transaccion, new LogroPendienteRepositorio(), otorgar(), Reloj.delSistema())
                .revisar(new Traza(UUID.randomUUID().toString()));
    }

    /** Un grupo que cierra su ciclo con un descargo abierto. */
    private UUID cierraConDescargoAbierto() {
        UUID grupo = fixtura.grupo();
        atrasoDe.put(grupo, Periodo.ATRASO_EN_PROCESO);
        var alCerrar = new OtorgarGrupoPerfectoAlCerrarseElCiclo(
                new Datos(dsl), otorgar(), new LogroPendienteRepositorio(), Reloj.delSistema());
        var aviso = new CicloCerrado(UUID.randomUUID(), UUID.randomUUID(), grupo, 1);
        Salida salida = transaccion.execute(t -> alCerrar.procesar(aviso));
        assertThat(salida).isEqualTo(Salida.PENDIENTE);
        return grupo;
    }

    private String estado(UUID grupo) {
        return dslFixtura
                .fetchOne(
                        "SELECT estado || ' ' || (resuelto_en IS NOT NULL) FROM transparencia.logro_pendiente WHERE grupo_id = ?",
                        grupo)
                .get(0, String.class);
    }

    private int otorgados(UUID grupo) {
        return contar("SELECT count(*)::int FROM transparencia.logro_de_grupo WHERE grupo_id = ?", grupo);
    }

    private int avisosAGarantia(UUID grupo) {
        return contar(
                "SELECT count(*)::int FROM transparencia.evento_dominio WHERE tipo = 'transparencia.grupo_perfecto_otorgado' AND payload ->> 'grupoId' = ?",
                grupo.toString());
    }

    @Test
    @DisplayName(
            "correcto: mientras el descargo sigue abierto espera; a favor de la persona, otorga una vez y avisa a garantia")
    void seResuelveAFavor() {
        UUID grupo = cierraConDescargoAbierto();

        assertThat(revisar().siguen()).isEqualTo(1);
        assertThat(estado(grupo)).isEqualTo("PENDIENTE false");
        assertThat(otorgados(grupo)).isZero();

        atrasoDe.put(grupo, Periodo.ATRASO_RECUPERADO);
        assertThat(revisar().otorgados()).isEqualTo(1);
        assertThat(revisar().otorgados()).as("ya no espera").isZero();

        assertThat(estado(grupo)).isEqualTo("OTORGADO true");
        assertThat(otorgados(grupo)).isEqualTo(1);
        assertThat(avisosAGarantia(grupo)).isEqualTo(1);
    }

    @Test
    @DisplayName("correcto: si el atraso queda firme, se descarta sin otorgar ni avisar a garantia")
    void quedaFirme() {
        UUID grupo = cierraConDescargoAbierto();
        atrasoDe.put(grupo, Periodo.ATRASO_FIRME);

        assertThat(revisar().descartados()).isEqualTo(1);

        assertThat(estado(grupo)).isEqualTo("NO_CORRESPONDE true");
        assertThat(otorgados(grupo)).isZero();
        assertThat(avisosAGarantia(grupo)).isZero();
    }

    @Test
    @DisplayName(
            "invalido: si los duenos no responden por un grupo, ese sigue pendiente y los demas se resuelven igual")
    void unoCaidoNoFrenaALosDemas() {
        UUID caido = cierraConDescargoAbierto();
        UUID sano = cierraConDescargoAbierto();
        seCaeCon.put(caido, new IllegalStateException("timeout"));
        atrasoDe.put(sano, Periodo.ATRASO_RECUPERADO);

        var vuelta = revisar();

        assertThat(vuelta.conError()).isEqualTo(1);
        assertThat(vuelta.otorgados()).isEqualTo(1);
        assertThat(vuelta.edadDeLaMasVieja()).isPositive();
        assertThat(estado(caido)).isEqualTo("PENDIENTE false");
        assertThat(estado(sano)).isEqualTo("OTORGADO true");

        seCaeCon.clear();
        atrasoDe.put(caido, Periodo.ATRASO_RECUPERADO);
        var despues = revisar();
        assertThat(despues.otorgados()).isEqualTo(1);
        assertThat(despues.edadDeLaMasVieja()).isEqualTo(Duration.ZERO);
    }

    @Test
    @DisplayName("concurrencia: dos vueltas a la vez otorgan una sola vez")
    void dosVueltasALaVez() {
        UUID grupo = cierraConDescargoAbierto();
        atrasoDe.put(grupo, Periodo.ATRASO_RECUPERADO);

        var una = CompletableFuture.supplyAsync(this::revisar);
        var otra = CompletableFuture.supplyAsync(this::revisar);

        assertThat(una.join().conError() + otra.join().conError()).isZero();
        assertThat(otorgados(grupo)).isEqualTo(1);
        assertThat(avisosAGarantia(grupo)).isEqualTo(1);
        assertThat(estado(grupo)).isEqualTo("OTORGADO true");
    }

    /** Lo que lee ALR-71: cuantos esperan hace mas de 30 dias, y a cuantos no los mira nadie hace mas de tres horas. */
    private String demorados() {
        return (String)
                dslFixtura.fetchValue("SELECT cuantos || ' ' || sin_revisar FROM aportes.fn_ops_logros_pendientes(30)");
    }

    private void llevaEsperando(UUID grupo, int dias) {
        dslFixtura.execute(
                "UPDATE transparencia.logro_pendiente SET pendiente_desde = now() - make_interval(days => ?) WHERE grupo_id = ?",
                dias,
                grupo);
    }

    @Test
    @DisplayName(
            "limite: a los 29 dias no avisa y a los 31 si; dice si la revision lo mira, y al resolverse deja de avisar")
    void avisaSiEsperaDeMas() {
        UUID grupo = cierraConDescargoAbierto();
        llevaEsperando(grupo, 29);
        assertThat(demorados()).isEqualTo("0 0");

        llevaEsperando(grupo, 31);
        assertThat(demorados()).as("nadie lo miro").isEqualTo("1 1");

        revisar();
        assertThat(demorados()).as("lo miro y sigue abierto").isEqualTo("1 0");

        atrasoDe.put(grupo, Periodo.PUNTUAL);
        revisar();
        assertThat(demorados()).isEqualTo("0 0");
    }
}
