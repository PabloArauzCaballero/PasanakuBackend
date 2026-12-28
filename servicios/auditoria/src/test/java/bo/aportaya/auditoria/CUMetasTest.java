package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.auditoria.aplicacion.CU98FijarMetas;
import bo.aportaya.auditoria.aplicacion.CU98FijarMetas.Propuesta;
import bo.aportaya.auditoria.dominio.AreasVisibles;
import bo.aportaya.auditoria.dominio.Meta;
import bo.aportaya.auditoria.infraestructura.BitacoraRepositorio;
import bo.aportaya.auditoria.infraestructura.MetaRepositorio;
import bo.aportaya.auditoria.infraestructura.TableroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-98 · las metas (D1): propone una persona, aprueba otra, antes de que el periodo empiece. */
class CUMetasTest extends BaseDeRegistroDeIndicadores {

    private static final Set<String> RIESGOS = Set.of("Riesgos");

    /** 2026-09-30 23:59 en La Paz: octubre todavia no empezo. */
    private static final Instant ANTES = Instant.parse("2026-10-01T03:59:00Z");

    /** 2026-10-01 00:00 en La Paz. */
    private static final Instant EMPEZADO = Instant.parse("2026-10-01T04:00:00Z");

    private String codigo;
    private UUID jefa;
    private UUID direccion;

    @BeforeEach
    void indicador() {
        codigo = codigoNuevo();
        fixtura.definicion(codigo, "RIESGO", "MENOR_ES_MEJOR", 0, "v1");
        jefa = fixtura.usuario();
        direccion = fixtura.usuario();
    }

    @Test
    @DisplayName("aprobada por otra persona, el tablero la muestra; propuesta, no")
    void soloLaAprobadaSeMuestra() {
        registrar(calculado(codigo, "4", "BOB", "2026-10", 6, false));
        Meta propuesta = proponer(ANTES, jefa, "5");

        assertThat(publicados(codigo, "2026-10").getFirst().meta()).isEmpty();

        Meta aprobada = aprobar(ANTES, direccion, propuesta.id(), propuesta.version());

        assertThat(aprobada.aprobada()).isTrue();
        var tarjeta = publicados(codigo, "2026-10").getFirst();
        assertThat(tarjeta.meta()).hasValueSatisfying(m -> assertThat(m).isEqualByComparingTo("5"));
        assertThat(tarjeta.cumpleMeta()).contains(true);
        // Repetir la aprobacion devuelve lo mismo.
        assertThat(aprobar(ANTES, direccion, propuesta.id(), propuesta.version()))
                .isEqualTo(aprobada);
    }

    @Test
    @DisplayName("rechaza proponer o aprobar la meta de un periodo que ya empezo")
    void periodoEmpezado() {
        rechaza("AP-CU98-08", 422, () -> proponer(EMPEZADO, jefa, "5"));
        Meta propuesta = proponer(ANTES, jefa, "5");

        rechaza("AP-CU98-08", 422, () -> aprobar(EMPEZADO, direccion, propuesta.id(), propuesta.version()));
    }

    @Test
    @DisplayName("rechaza que apruebe quien propuso, una version vieja y cambiar una aprobada")
    void quienYCuando() {
        Meta primera = proponer(ANTES, jefa, "5");
        rechaza("AP-CU98-11", 403, () -> aprobar(ANTES, jefa, primera.id(), primera.version()));

        Meta cambiada = proponer(ANTES, jefa, "6");
        assertThat(cambiada.id()).isEqualTo(primera.id());
        rechaza("AP-CU98-13", 409, () -> aprobar(ANTES, direccion, primera.id(), primera.version()));

        aprobar(ANTES, direccion, cambiada.id(), cambiada.version());
        rechaza("AP-CU98-12", 409, () -> proponer(ANTES, jefa, "7"));
        rechaza("AP-CU98-12", 409, () -> aprobar(ANTES, fixtura.usuario(), cambiada.id(), cambiada.version() + 1));
    }

    @Test
    @DisplayName("rechaza a quien no ve el area del indicador, sin decirle si la meta existe")
    void deOtraArea() {
        Meta propuesta = proponer(ANTES, jefa, "5");

        rechaza(
                "AP-CU98-09",
                422,
                () -> en(() -> metas(ANTES)
                        .proponer(
                                new Propuesta(codigo, "BOB", "2026-11", BigDecimal.ONE),
                                de(jefa),
                                Set.of("Comercial"))));
        rechaza(
                "AP-CU98-10",
                404,
                () -> en(() ->
                        metas(ANTES).aprobar(propuesta.id(), propuesta.version(), de(direccion), Set.of("Comercial"))));
        assertThat(en(() -> metas(ANTES).listar(de(jefa), Set.of("Comercial"), 1, 50))
                        .items())
                .extracting(Meta::codigo)
                .doesNotContain(codigo);
        assertThat(en(() -> metas(ANTES).listar(de(jefa), AreasVisibles.TODAS, 1, 50))
                        .items())
                .extracting(Meta::codigo)
                .contains(codigo);
    }

    private Meta proponer(Instant cuando, UUID quien, String valor) {
        return en(() -> metas(cuando)
                .proponer(new Propuesta(codigo, "BOB", "2026-10", new BigDecimal(valor)), de(quien), RIESGOS));
    }

    private Meta aprobar(Instant cuando, UUID quien, UUID id, int version) {
        return en(() -> metas(cuando).aprobar(id, version, de(quien), RIESGOS));
    }

    private static CU98FijarMetas metas(Instant cuando) {
        return new CU98FijarMetas(
                new Datos(dsl),
                new MetaRepositorio(),
                new TableroRepositorio(),
                new BitacoraRepositorio(),
                Reloj.fijo(cuando));
    }

    private static ContextoSesion de(UUID persona) {
        return ContextoSesion.de(
                persona, "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    /** Con el rol del servicio, como corre de verdad. */
    private static <T> T en(Supplier<T> que) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_auditoria");
            return que.get();
        });
    }

    private static void rechaza(String codigoDeError, int estado, Supplier<?> que) {
        assertThatThrownBy(que::get).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> {
            assertThat(e.codigo().valor()).isEqualTo(codigoDeError);
            assertThat(e.estadoHttp()).isEqualTo(estado);
        });
    }
}
