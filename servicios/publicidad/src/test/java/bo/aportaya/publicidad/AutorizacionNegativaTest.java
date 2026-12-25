package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.publicidad.aplicacion.CU110AltaDeAnunciante.EntradaAnunciante;
import bo.aportaya.publicidad.aplicacion.CU113EntregarAnuncio;
import bo.aportaya.publicidad.aplicacion.PropiedadDeAnunciante;
import bo.aportaya.publicidad.infraestructura.PropiedadRepositorio;
import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

/**
 * H1.S2.M12 · D8-B (Pablo, 2026-12-10): el usuario con rol ANUNCIANTE opera SOLO lo de SU anunciante. PostgreSQL real, el
 * servicio real y recursos reales (cuenta, campana, conjunto, pieza, impresion y clic). Tres niveles del contrato
 * (regla 65): CORRECTO (el duenio pasa; backoffice pasa), LIMITE (anunciante sin duenio, recurso inexistente: cerrado),
 * INVALIDO (el anunciante B sobre el recurso del anunciante A: 403).
 */
class AutorizacionNegativaTest extends EscenarioDeCampana {

    private static final Set<String> ANUNCIANTE = Set.of("PUBLICIDAD_CAMPANA_GESTIONAR");
    private static final Set<String> BACKOFFICE = Set.of("PUBLICIDAD_ANUNCIANTES");

    private PropiedadDeAnunciante propiedad;
    private ContextoSesion elDuenoA;
    private ContextoSesion elDuenoB;
    private Entregable deA;
    private UUID impresionDeA;
    private UUID clicDeA;
    private UUID anuncianteSinDueno;
    private UUID cuentaSinDueno;

    @BeforeEach
    void propiedadYSegundoAnunciante() {
        propiedad = new PropiedadDeAnunciante(new bo.aportaya.plataforma.datos.Datos(dsl), new PropiedadRepositorio());
        elDuenoA = contextoDe(duenoDelAnuncianteId);

        UUID usuarioB = fixtura.usuario();
        elDuenoB = contextoDe(usuarioB);
        transaccion.execute(t -> anuncianteCU.darDeAlta(
                new EntradaAnunciante(
                        "ORGANIZADOR",
                        fixtura.organizador("HABILITADO"),
                        null,
                        usuarioB,
                        "Anunciante B",
                        new BigDecimal("500.00"),
                        "BOB"),
                operaciones));

        var sinDueno = transaccion.execute(t -> anuncianteCU.darDeAlta(
                new EntradaAnunciante(
                        "ORGANIZADOR",
                        fixtura.organizador("HABILITADO"),
                        null,
                        null,
                        "Sin duenio",
                        new BigDecimal("500.00"),
                        "BOB"),
                operaciones));
        anuncianteSinDueno = sinDueno.anuncianteId();
        cuentaSinDueno = sinDueno.cuentaPublicitariaId();

        deA = campanaEnAire("1000.00", "50.00", "10.00", "CPM");
        var entrega = transaccion.execute(
                t -> entregaCU.entregar(new CU113EntregarAnuncio.Entrada(espacioId, null), operaciones));
        impresionDeA = entrega.impresionId();
        clicDeA = transaccion
                .execute(t -> entregaCU.registrarClic(impresionDeA, operaciones))
                .clicId();
    }

    /** El servicio real corre dentro de la transaccion del caso de uso (en produccion, la del {@code @Transactional}). */
    private void en(Runnable accion) {
        transaccion.executeWithoutResult(t -> accion.run());
    }

    private void porCadaRecursoDeA(
            BiConsumer<String, Runnable> casoPorRecurso, ContextoSesion actor, Set<String> perm) {
        casoPorRecurso.accept("anunciante", () -> en(() -> propiedad.exigirAnunciante(anuncianteId, actor, perm)));
        casoPorRecurso.accept("cuenta", () -> en(() -> propiedad.exigirCuenta(cuentaId, actor, perm)));
        casoPorRecurso.accept("campana", () -> en(() -> propiedad.exigirCampana(deA.campanaId(), actor, perm)));
        casoPorRecurso.accept("conjunto", () -> en(() -> propiedad.exigirConjunto(deA.conjuntoId(), actor, perm)));
        casoPorRecurso.accept("pieza", () -> en(() -> propiedad.exigirPieza(deA.piezaId(), actor, perm)));
        casoPorRecurso.accept("impresion", () -> en(() -> propiedad.exigirImpresion(impresionDeA, actor, perm)));
        casoPorRecurso.accept("clic", () -> en(() -> propiedad.exigirClic(clicDeA, actor, perm)));
    }

    @Test
    @DisplayName("CORRECTO · el duenio opera cada recurso de su anunciante")
    void elDuenoOperaLoSuyo() {
        porCadaRecursoDeA(
                (recurso, accion) -> assertThatCode(accion::run)
                        .as("el duenio sobre su %s", recurso)
                        .doesNotThrowAnyException(),
                elDuenoA,
                ANUNCIANTE);
    }

    @Test
    @DisplayName("CORRECTO · backoffice (PUBLICIDAD_ANUNCIANTES) opera como hasta hoy, sea de quien sea")
    void backofficeNoCambia() {
        porCadaRecursoDeA(
                (recurso, accion) -> assertThatCode(accion::run)
                        .as("backoffice sobre %s", recurso)
                        .doesNotThrowAnyException(),
                operaciones,
                BACKOFFICE);
        assertThatCode(() -> propiedad.exigirBackoffice(BACKOFFICE)).doesNotThrowAnyException();
        assertThatCode(() -> propiedad.exigirBackoffice(Set.of("PUBLICIDAD_ADMINISTRAR")))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("INVALIDO · el anunciante B sobre cada recurso del anunciante A: 403 (AccessDeniedException)")
    void bSobreLoDeA() {
        porCadaRecursoDeA(
                (recurso, accion) -> assertThatThrownBy(accion::run)
                        .as("B sobre la %s de A", recurso)
                        .isInstanceOf(AccessDeniedException.class),
                elDuenoB,
                ANUNCIANTE);
    }

    @Test
    @DisplayName("INVALIDO · quien no es duenio de nada ni es backoffice (permisos vacios) tampoco pasa")
    void sinPermisosNiPropiedad() {
        porCadaRecursoDeA(
                (recurso, accion) -> assertThatThrownBy(accion::run)
                        .as("%s sin permisos ni propiedad", recurso)
                        .isInstanceOf(AccessDeniedException.class),
                contextoDe(fixtura.usuario()),
                Set.of());
    }

    @Test
    @DisplayName("LIMITE · un anunciante SIN duenio asignado lo opera solo backoffice: ni el 'usuario de A' ni B pasan")
    void anuncianteSinDueno() {
        assertThatThrownBy(() -> en(() -> propiedad.exigirAnunciante(anuncianteSinDueno, elDuenoA, ANUNCIANTE)))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> en(() -> propiedad.exigirCuenta(cuentaSinDueno, elDuenoB, ANUNCIANTE)))
                .isInstanceOf(AccessDeniedException.class);
        assertThatCode(() -> en(() -> propiedad.exigirCuenta(cuentaSinDueno, operaciones, BACKOFFICE)))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("LIMITE · un recurso inexistente se contesta igual que uno ajeno (403), sin enumerar ids")
    void recursoInexistente() {
        UUID inexistente = UUID.randomUUID();
        assertThatThrownBy(() -> en(() -> propiedad.exigirCampana(inexistente, elDuenoA, ANUNCIANTE)))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> en(() -> propiedad.exigirImpresion(inexistente, elDuenoA, ANUNCIANTE)))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("INVALIDO · la entrega de un anuncio (elige entre TODAS las campanas) no es del usuario anunciante")
    void entregarEsDeBackoffice() {
        assertThatThrownBy(() -> propiedad.exigirBackoffice(ANUNCIANTE)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName(
            "D8-B · el alta guarda el usuario duenio del anunciante; sin usuario queda sin duenio (solo backoffice)")
    void guardaElDuenio() {
        UUID dueno = fixtura.usuario();
        UUID organizadorId = fixtura.organizador("HABILITADO");
        var conDueno = transaccion.execute(t -> anuncianteCU.darDeAlta(
                new EntradaAnunciante("ORGANIZADOR", organizadorId, null, dueno, "Con duenio", null, "BOB"),
                operaciones));
        assertThat(contar(
                        "SELECT count(*)::int FROM publicidad.anunciante WHERE id = ? AND usuario_dueno_id = ?",
                        conDueno.anuncianteId(),
                        dueno))
                .isEqualTo(1);

        UUID otroOrganizador = fixtura.organizador("HABILITADO");
        var sinDueno = transaccion.execute(t -> anuncianteCU.darDeAlta(
                new EntradaAnunciante("ORGANIZADOR", otroOrganizador, null, null, "Sin duenio", null, "BOB"),
                operaciones));
        assertThat(contar(
                        "SELECT count(*)::int FROM publicidad.anunciante WHERE id = ? AND usuario_dueno_id IS NULL",
                        sinDueno.anuncianteId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rls: con el rol REAL del servicio (svc_publicidad) y la sesion del duenio, la guarda ve sus recursos y"
                    + " el de otro sigue siendo 403")
    void conElRolRealDelServicio() {
        var visto = new java.util.LinkedHashMap<String, String>();
        porCadaRecursoDeA(
                (recurso, accion) -> {
                    try {
                        transaccion.executeWithoutResult(t -> {
                            dsl.execute("SET LOCAL ROLE svc_publicidad");
                            accion.run();
                        });
                        visto.put(recurso, "pasa");
                    } catch (AccessDeniedException e) {
                        visto.put(recurso, "403");
                    }
                },
                elDuenoA,
                ANUNCIANTE);
        assertThat(visto.values())
                .as("lo que ve el duenio con el rol real: %s", visto)
                .containsOnly("pasa");

        var ajeno = new java.util.LinkedHashMap<String, String>();
        porCadaRecursoDeA(
                (recurso, accion) -> {
                    try {
                        transaccion.executeWithoutResult(t -> {
                            dsl.execute("SET LOCAL ROLE svc_publicidad");
                            accion.run();
                        });
                        ajeno.put(recurso, "pasa");
                    } catch (AccessDeniedException e) {
                        ajeno.put(recurso, "403");
                    }
                },
                elDuenoB,
                ANUNCIANTE);
        assertThat(ajeno.values())
                .as("B con el rol real sobre lo de A: %s", ajeno)
                .containsOnly("403");
    }
}
