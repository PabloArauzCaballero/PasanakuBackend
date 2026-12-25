package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.grupos.aplicacion.Consultas;
import bo.aportaya.grupos.infraestructura.CalendarioDeAportesRepositorio;
import bo.aportaya.grupos.infraestructura.ConsultasRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * F1.S4.M2 (L3 DINERO-002) y D1 (Pablo, 2026-12-08) · {@code Consultas.usuarioDelAlias} sobre PostgreSQL real y con
 * el rol de produccion ({@code svc_grupos}), SIN rol de sistema. Cierra {@code campania-cu-principales} H6.S4.M1 y
 * H3.S6.M1.
 *
 * <p>D1: la politica de fila {@code pol_participante_companero} deja resolver el alias de quien COMPARTE GRUPO con la
 * sesion (ambos ACTIVOS) y de nadie mas. Antes se leia como sistema: cualquier sesion resolvia cualquier alias.
 * F1.S4.M2: un alias compartido por dos personas NO resuelve a ninguna, porque la transferencia iria a quien ganara
 * el {@code LIMIT 1}. Datos sinteticos.
 *
 * <p>Correcto: un companero. Limite: la misma persona en dos grupos; dos grupos y solo uno compartido; el alias propio.
 * Invalido: fuera del grupo, sesion no ACTIVA, companero retirado, alias de dos personas, inexistente, escritura.
 */
class AliasDeTransferenciaRepositorioTest extends BaseDeCU60 {

    private Consultas consultas;

    @BeforeEach
    void preparar() {
        consultas = new Consultas(new Datos(dsl), new ConsultasRepositorio(), new CalendarioDeAportesRepositorio());
    }

    private void participante(UUID grupo, UUID usuario, String alias, String estado) {
        dslFixtura.execute(
                """
                INSERT INTO grupos.participante
                  (id, grupo_id, usuario_id, alias, estado, es_organizador, fecha_ingreso,
                   reputacion_al_ingresar, aportes_realizados, aportes_en_mora)
                VALUES (?, ?, ?, ?, ?, false, now(), 0, 0, 0)
                """,
                UUID.randomUUID(),
                grupo,
                usuario,
                alias,
                estado);
    }

    private void participante(UUID grupo, UUID usuario, String alias) {
        participante(grupo, usuario, alias, "ACTIVO");
    }

    private static ContextoSesion sesionDe(UUID usuario) {
        return ContextoSesion.de(
                usuario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    /** {@code usuario} resuelve {@code alias} con svc_grupos y su propia sesion (RLS aplicada, sin elevar). */
    private Optional<UUID> resolver(UUID usuario, String alias) {
        return transaccion.execute(s -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            return consultas.usuarioDelAlias(alias, sesionDe(usuario));
        });
    }

    @Test
    @DisplayName("correcto · un companero de grupo (ambos ACTIVOS) resuelve el alias del otro")
    void aliasDeUnCompanero() {
        String alias = "alias-" + UUID.randomUUID();
        UUID grupo = fixtura.grupoConformado(4);
        UUID yo = fixtura.usuario();
        UUID companero = fixtura.usuario();
        participante(grupo, yo, "yo-" + UUID.randomUUID());
        participante(grupo, companero, alias);

        assertThat(resolver(yo, alias)).contains(companero);
    }

    @Test
    @DisplayName("limite · la misma persona con el alias en dos grupos es una sola persona")
    void mismaPersonaEnDosGrupos() {
        String alias = "alias-" + UUID.randomUUID();
        UUID yo = fixtura.usuario();
        UUID companero = fixtura.usuario();
        UUID g1 = fixtura.grupoConformado(4);
        UUID g2 = fixtura.grupoConformado(4);
        participante(g1, yo, "yo-" + UUID.randomUUID());
        participante(g2, yo, "yo2-" + UUID.randomUUID());
        participante(g1, companero, alias);
        participante(g2, companero, alias);

        assertThat(resolver(yo, alias)).contains(companero);
    }

    @Test
    @DisplayName("limite · con dos grupos y solo UNO compartido, se resuelve el del grupo compartido")
    void soloElGrupoCompartido() {
        String alias = "alias-" + UUID.randomUUID();
        UUID yo = fixtura.usuario();
        UUID companero = fixtura.usuario();
        UUID ajeno = fixtura.usuario();
        UUID compartido = fixtura.grupoConformado(4);
        UUID otro = fixtura.grupoConformado(4);
        participante(compartido, yo, "yo-" + UUID.randomUUID());
        participante(compartido, companero, alias);
        // Otra persona, en un grupo donde yo NO estoy, con el MISMO alias: no cuenta, porque no la veo.
        participante(otro, ajeno, alias);

        assertThat(resolver(yo, alias)).contains(companero);
    }

    @Test
    @DisplayName("limite · el alias propio resuelve a uno mismo (la politica deja ver la fila propia)")
    void elAliasPropio() {
        String alias = "alias-" + UUID.randomUUID();
        UUID yo = fixtura.usuario();
        participante(fixtura.grupoConformado(4), yo, alias);

        assertThat(resolver(yo, alias)).contains(yo);
    }

    @Test
    @DisplayName("invalido · quien NO comparte grupo con el dueno del alias no lo resuelve")
    void fueraDelGrupo() {
        String alias = "alias-" + UUID.randomUUID();
        UUID yo = fixtura.usuario();
        UUID ajeno = fixtura.usuario();
        participante(fixtura.grupoConformado(4), yo, "yo-" + UUID.randomUUID());
        participante(fixtura.grupoConformado(4), ajeno, alias);

        assertThat(resolver(yo, alias)).isEmpty();
    }

    @Test
    @DisplayName("invalido · una persona sin ningun grupo no resuelve el alias de nadie")
    void sinGrupo() {
        String alias = "alias-" + UUID.randomUUID();
        participante(fixtura.grupoConformado(4), fixtura.usuario(), alias);

        assertThat(resolver(fixtura.usuario(), alias)).isEmpty();
    }

    @Test
    @DisplayName("invalido · una sesion que en el grupo NO esta ACTIVA (invitada) no resuelve a los companeros")
    void sesionNoActiva() {
        String alias = "alias-" + UUID.randomUUID();
        UUID grupo = fixtura.grupoConformado(4);
        UUID invitado = fixtura.usuario();
        participante(grupo, invitado, "inv-" + UUID.randomUUID(), "INVITADO");
        participante(grupo, fixtura.usuario(), alias);

        assertThat(resolver(invitado, alias)).isEmpty();
    }

    @Test
    @DisplayName("invalido · un companero que ya se RETIRO no es destino de una transferencia")
    void companeroRetirado() {
        String alias = "alias-" + UUID.randomUUID();
        UUID grupo = fixtura.grupoConformado(4);
        UUID yo = fixtura.usuario();
        participante(grupo, yo, "yo-" + UUID.randomUUID());
        participante(grupo, fixtura.usuario(), alias, "RETIRADO");

        assertThat(resolver(yo, alias)).isEmpty();
    }

    @Test
    @DisplayName("invalido · el mismo alias en dos companeros distintos no resuelve a ninguno")
    void aliasDeDosPersonas() {
        String alias = "alias-" + UUID.randomUUID();
        UUID grupo = fixtura.grupoConformado(4);
        UUID yo = fixtura.usuario();
        participante(grupo, yo, "yo-" + UUID.randomUUID());
        participante(grupo, fixtura.usuario(), alias);
        participante(grupo, fixtura.usuario(), alias);

        assertThat(resolver(yo, alias)).isEmpty();
    }

    @Test
    @DisplayName("invalido · un alias inexistente no resuelve")
    void aliasInexistente() {
        UUID yo = fixtura.usuario();
        participante(fixtura.grupoConformado(4), yo, "yo-" + UUID.randomUUID());

        assertThat(resolver(yo, "alias-" + UUID.randomUUID())).isEmpty();
    }

    @Test
    @DisplayName("invalido · la politica es de LECTURA: un companero no modifica la fila del otro")
    void elCompaneroNoEscribe() {
        String alias = "alias-" + UUID.randomUUID();
        UUID grupo = fixtura.grupoConformado(4);
        UUID yo = fixtura.usuario();
        UUID companero = fixtura.usuario();
        participante(grupo, yo, "yo-" + UUID.randomUUID());
        participante(grupo, companero, alias);

        int tocadas = transaccion.execute(s -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            return new Datos(dsl)
                    .conContexto(
                            sesionDe(yo),
                            c -> c.execute(
                                    "UPDATE grupos.participante SET alias = 'secuestrado' WHERE usuario_id = ?",
                                    companero));
        });

        assertThat(tocadas).isZero();
        assertThat(resolver(yo, alias)).contains(companero);
    }

    private Optional<UUID> resolverV2(UUID usuario, String alias) {
        return transaccion.execute(s -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            return consultas.usuarioDelAliasOError(alias, sesionDe(usuario));
        });
    }

    @Test
    @DisplayName("v2 correcto · un companero resuelve; un alias inexistente es vacio (no es un error)")
    void v2CorrectoEInexistente() {
        String alias = "alias-" + UUID.randomUUID();
        UUID grupo = fixtura.grupoConformado(4);
        UUID yo = fixtura.usuario();
        UUID companero = fixtura.usuario();
        participante(grupo, yo, "yo-" + UUID.randomUUID());
        participante(grupo, companero, alias);

        assertThat(resolverV2(yo, alias)).contains(companero);
        assertThat(resolverV2(yo, "alias-" + UUID.randomUUID())).isEmpty();
    }

    @Test
    @DisplayName("v2 limite · la misma persona en dos grupos con el alias NO es ambigua")
    void v2MismaPersonaNoEsAmbigua() {
        String alias = "alias-" + UUID.randomUUID();
        UUID yo = fixtura.usuario();
        UUID companero = fixtura.usuario();
        UUID g1 = fixtura.grupoConformado(4);
        UUID g2 = fixtura.grupoConformado(4);
        participante(g1, yo, "yo-" + UUID.randomUUID());
        participante(g2, yo, "yo2-" + UUID.randomUUID());
        participante(g1, companero, alias);
        participante(g2, companero, alias);

        assertThat(resolverV2(yo, alias)).contains(companero);
    }

    @Test
    @DisplayName("v2 invalido · homonimos (dos personas con el mismo alias) -> AP-CU12-20, no un destino al azar")
    void v2HomonimosSon422() {
        String alias = "alias-" + UUID.randomUUID();
        UUID grupo = fixtura.grupoConformado(4);
        UUID yo = fixtura.usuario();
        participante(grupo, yo, "yo-" + UUID.randomUUID());
        participante(grupo, fixtura.usuario(), alias);
        participante(grupo, fixtura.usuario(), alias);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> resolverV2(yo, alias))
                .isInstanceOf(bo.aportaya.plataforma.dominio.ErrorDeNegocio.class)
                .satisfies(e -> assertThat(((bo.aportaya.plataforma.dominio.ErrorDeNegocio) e)
                                .codigo()
                                .toString())
                        .isEqualTo("AP-CU12-20"));
    }
}
