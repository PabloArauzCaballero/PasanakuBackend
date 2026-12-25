package bo.aportaya.transparencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.transparencia.aplicacion.ConsultarDistribucionPorEtapa;
import bo.aportaya.transparencia.aplicacion.ConsultarDistribucionPorEtapa.ConteoDeEtapa;
import bo.aportaya.transparencia.aplicacion.ConsultarResumenDeCierreDeGrupo;
import bo.aportaya.transparencia.infraestructura.EtapaRepositorio;
import bo.aportaya.transparencia.infraestructura.ModeloRepositorio;
import bo.aportaya.transparencia.infraestructura.ResumenDeGrupoRepositorio;
import bo.aportaya.transparencia.infraestructura.clientes.GruposPorHttp;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

/**
 * D10 (Pablo, 2026-12-08): los dos agregados de reputacion contra PostgreSQL real. Correcto (conteos exactos),
 * limite (la frontera entre etapas, el ultimo tramo que incluye su tope, el grupo sin hechos, impacto cero) e invalido
 * (quien no es integrante no llega a la consulta). Grupos es un DOBLE declarado; su forma la cubre
 * {@code GruposPorHttpPactoContratoTest}. Datos sinteticos. El esquema de {@code evento_reputacion} es append-only:
 * cada prueba usa un grupo propio (real: {@code evento_reputacion.grupo_id} tiene FK) y los puntajes se miden por diferencia, sin borrar nada.
 */
class AgregadosRepositorioTest extends BaseDeEtapas {

    private ConsultarDistribucionPorEtapa distribucion;
    private ResumenDeGrupoRepositorio resumenes;

    @BeforeEach
    void preparar() {
        fixtura.catalogoDeReputacion();
        distribucion = new ConsultarDistribucionPorEtapa(
                new Datos(dsl), new ModeloRepositorio(), new EtapaRepositorio(), Reloj.delSistema());
        resumenes = new ResumenDeGrupoRepositorio();
    }

    private static ContextoSesion de(UUID usuario) {
        return ContextoSesion.de(
                usuario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    private List<ConteoDeEtapa> conteo() {
        return transaccion.execute(s -> distribucion.ejecutar(de(UUID.randomUUID())));
    }

    private static long personas(List<ConteoDeEtapa> c, String codigo) {
        return c.stream()
                .filter(e -> e.codigo().equals(codigo))
                .findFirst()
                .orElseThrow()
                .personas();
    }

    @Test
    @DisplayName("distribucion · correcto: suma una persona a su etapa y a ninguna otra; sin identidades en el tipo")
    void suma() {
        var antes = conteo();
        puntaje(fixtura.usuario(), "420.00", fixtura.modeloVigente(), "v1");
        var despues = conteo();

        assertThat(personas(despues, "RECUPERACION")).isEqualTo(personas(antes, "RECUPERACION") + 1);
        assertThat(despues).hasSameSizeAs(antes);
        for (var e : antes) {
            if (!e.codigo().equals("RECUPERACION")) {
                assertThat(personas(despues, e.codigo())).isEqualTo(e.personas());
            }
        }
        // El registro solo trae codigo, nombre, orden y cantidad: no hay campo que identifique a nadie.
        assertThat(ConteoDeEtapa.class.getRecordComponents())
                .extracting("name")
                .containsExactly("codigo", "nombre", "orden", "personas");
    }

    @Test
    @DisplayName(
            "distribucion · limite: el puntaje en la frontera entre dos etapas cuenta en la de arriba, una sola vez")
    void frontera() {
        var etapas = transaccion.execute(s -> new EtapaRepositorio().etapasDelModelo(dsl, fixtura.modeloVigente()));
        var primera = etapas.get(0);
        var segunda = etapas.get(1);
        assertThat(primera.hasta()).isEqualByComparingTo(segunda.desde());

        var antes = conteo();
        puntaje(fixtura.usuario(), primera.hasta().toPlainString(), fixtura.modeloVigente(), "v1");
        var despues = conteo();

        assertThat(personas(despues, segunda.codigo())).isEqualTo(personas(antes, segunda.codigo()) + 1);
        assertThat(personas(despues, primera.codigo())).isEqualTo(personas(antes, primera.codigo()));
        assertThat(despues.stream().mapToLong(ConteoDeEtapa::personas).sum())
                .isEqualTo(antes.stream().mapToLong(ConteoDeEtapa::personas).sum() + 1);
    }

    @Test
    @DisplayName("distribucion · limite: el tope de la ultima etapa se incluye; quien no tiene puntaje no se cuenta")
    void ultimaEtapaIncluyeSuTope() {
        var etapas = transaccion.execute(s -> new EtapaRepositorio().etapasDelModelo(dsl, fixtura.modeloVigente()));
        var ultima = etapas.get(etapas.size() - 1);

        var antes = conteo();
        puntaje(fixtura.usuario(), ultima.hasta().toPlainString(), fixtura.modeloVigente(), "v1");
        fixtura.usuario(); // una persona sin puntaje: no aparece en ninguna etapa
        var despues = conteo();

        assertThat(personas(despues, ultima.codigo())).isEqualTo(personas(antes, ultima.codigo()) + 1);
        assertThat(despues.stream().mapToLong(ConteoDeEtapa::personas).sum())
                .isEqualTo(antes.stream().mapToLong(ConteoDeEtapa::personas).sum() + 1);
        assertThat(despues).extracting(ConteoDeEtapa::orden).isSorted();
    }

    private void evento(UUID grupo, UUID usuario, String tipo, String impacto) {
        dslFixtura.execute(
                """
                INSERT INTO transparencia.evento_reputacion
                    (usuario_id, grupo_id, tipo, referencia_tipo, referencia_origen_id, impacto,
                     factor_afectado, descripcion, modelo_version, es_reversible, ocurrido_en)
                VALUES (?, ?, ?, 'GRUPO', ?, ?::numeric, 'PUNTUALIDAD_DE_APORTE', 'sintetico', 'v1', false, now())
                """,
                usuario,
                grupo,
                tipo,
                UUID.randomUUID(),
                impacto);
    }

    private ConsultarResumenDeCierreDeGrupo.Resumen resumen(UUID grupo, boolean integrante) {
        var caso = new ConsultarResumenDeCierreDeGrupo(new GruposDoble(integrante), new Datos(dsl), resumenes);
        return transaccion.execute(s -> caso.ejecutar(grupo, de(UUID.randomUUID())));
    }

    private static final class GruposDoble extends GruposPorHttp {
        private final boolean integrante;

        GruposDoble(boolean integrante) {
            super(org.springframework.web.client.RestClient.builder(), "http://no-se-usa");
            this.integrante = integrante;
        }

        @Override
        public boolean compartenGrupo(UUID grupoId, UUID usuarioId) {
            return integrante;
        }
    }

    @Test
    @DisplayName("cierre · correcto: cuenta hechos, suman, restan, personas distintas y por tipo, sin ids de persona")
    void cierreCuenta() {
        UUID grupo = fixtura.grupo();
        UUID ana = fixtura.usuario();
        UUID beto = fixtura.usuario();
        evento(grupo, ana, "APORTE_PUNTUAL", "5.00");
        evento(grupo, ana, "APORTE_PUNTUAL", "5.00");
        evento(grupo, beto, "APORTE_CON_RETRASO_LEVE", "-3.00");
        evento(grupo, beto, "GRUPO_COMPLETADO", "10.00");
        // Otro grupo: no se mezcla.
        evento(fixtura.grupo(), ana, "EXPULSION", "-50.00");

        var r = resumen(grupo, true);

        assertThat(r.totales().hechos()).isEqualTo(4);
        assertThat(r.totales().suman()).isEqualTo(3);
        assertThat(r.totales().restan()).isEqualTo(1);
        assertThat(r.totales().personas()).isEqualTo(2);
        assertThat(r.porTipo())
                .extracting("tipo", "cantidad")
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("APORTE_PUNTUAL", 2L),
                        org.assertj.core.groups.Tuple.tuple("APORTE_CON_RETRASO_LEVE", 1L),
                        org.assertj.core.groups.Tuple.tuple("GRUPO_COMPLETADO", 1L));
        assertThat(ConsultarResumenDeCierreDeGrupo.Totales.class.getRecordComponents())
                .extracting("name")
                .containsExactly("hechos", "suman", "restan", "personas");
        assertThat(ConsultarResumenDeCierreDeGrupo.PorTipo.class.getRecordComponents())
                .extracting("name")
                .containsExactly("tipo", "cantidad");
    }

    @Test
    @DisplayName("cierre · limite: grupo sin hechos responde todo en cero; un hecho de impacto cero ni suma ni resta")
    void cierreLimite() {
        UUID vacio = UUID.randomUUID();
        var r0 = resumen(vacio, true);
        assertThat(r0.totales().hechos()).isZero();
        assertThat(r0.totales().personas()).isZero();
        assertThat(r0.porTipo()).isEmpty();

        UUID grupo = fixtura.grupo();
        evento(grupo, fixtura.usuario(), "KYC_COMPLETADO", "0.00");
        var r1 = resumen(grupo, true);
        assertThat(r1.totales().hechos()).isEqualTo(1);
        assertThat(r1.totales().suman()).isZero();
        assertThat(r1.totales().restan()).isZero();
        assertThat(r1.totales().personas()).isEqualTo(1);
    }

    @Test
    @DisplayName("cierre · invalido: quien no es integrante recibe acceso denegado y la consulta ni se hace")
    void cierreNoIntegrante() {
        UUID grupo = fixtura.grupo();
        evento(grupo, fixtura.usuario(), "APORTE_PUNTUAL", "5.00");

        assertThatThrownBy(() -> resumen(grupo, false)).isInstanceOf(AccessDeniedException.class);
    }
}
