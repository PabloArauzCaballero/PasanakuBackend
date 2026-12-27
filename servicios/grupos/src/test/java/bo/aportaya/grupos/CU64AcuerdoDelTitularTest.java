package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.grupos.aplicacion.CU64TraspasarCupo;
import bo.aportaya.grupos.aplicacion.InterruptoresDeGrupos;
import bo.aportaya.grupos.infraestructura.AcuerdoRepositorio;
import bo.aportaya.grupos.infraestructura.TraspasoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.UUID;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * El acuerdo de traspaso se votó contra el titular de ESE momento. Si el cupo ya cambió de manos con otro acuerdo, el
 * voto viejo no sirve para quitárselo al titular nuevo. Es el caso sin carrera de
 * {@code CU64TraspasoConcurrenteTest.sinTitularQueComprobar} (CU-66): el segundo pedido llega después del commit del
 * primero. Contra Postgres real; datos sintéticos.
 */
class CU64AcuerdoDelTitularTest extends BaseDeCU64 {

    private UUID acuerdoAprobado(UUID grupo, UUID cupo, UUID entrante) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO grupos.acuerdo
                    (id, grupo_id, tipo, descripcion, propuesto_por, quorum_requerido, votos_a_favor,
                     votos_en_contra, abstenciones, estado, referencia_afectada_id, entrante_participante_id,
                     abierto_en, cierra_en)
                VALUES (?, ?, 'ADMISION_REEMPLAZO', 'acuerdo del titular', ?, 0.600, 3, 0, 0, 'APROBADO', ?, ?,
                        now() - interval '2 days', now() - interval '1 day')
                """,
                id,
                grupo,
                fixtura.usuario(),
                cupo,
                entrante);
        return id;
    }

    @Test
    @DisplayName("Dado un cupo ya traspasado a X con su acuerdo · Cuando llega el acuerdo de Y votado antes de ese "
            + "traspaso · Entonces AP-CU64-01 y X conserva el cupo")
    void acuerdoVotadoContraOtroTitular() {
        Escenario e = escenarioConTurno();
        UUID x = e.entrante();
        UUID y = fixtura.participanteSuelto(e.grupo());
        UUID ax = acuerdoAprobado(e.grupo(), e.cupo(), x);
        UUID ay = acuerdoAprobado(e.grupo(), e.cupo(), y);

        ejecutarConAcuerdo(e, ax);

        assertThatThrownBy(() -> ejecutarConAcuerdo(new Escenario(e.grupo(), e.cupo(), x, y), ay))
                .isInstanceOf(ErrorDeNegocio.class)
                .extracting(error -> ((ErrorDeNegocio) error).codigo().toString())
                .isEqualTo("AP-CU64-01");
        assertThat(titularDelCupo(e.cupo())).isEqualTo(x);
        assertThat(estadoDelParticipante(x)).isEqualTo("ACTIVO");
        assertThat(dslFixtura.fetchCount(
                        DSL.table("grupos.traspaso_cupo"), DSL.field("cupo_id").eq(e.cupo())))
                .isEqualTo(1);
        assertThat(dslFixtura.fetchValue("SELECT estado FROM grupos.acuerdo WHERE id = ?", ay))
                .isEqualTo("APROBADO");
    }

    @Test
    @DisplayName("rechaza un traspaso ya votado con el interruptor apagado: el cupo no cambia y el acuerdo no se gasta")
    void apagadoNoSeTraspasa() {
        Escenario e = escenarioConTurno();
        UUID acuerdo = acuerdoAprobado(e.grupo(), e.cupo(), e.entrante());

        assertThatThrownBy(() -> ejecutarConAcuerdo(apagado(), e, acuerdo))
                .hasMessageContaining("Todavía no está disponible")
                .extracting(error -> ((ErrorDeNegocio) error).codigo().toString())
                .isEqualTo("AP-CU64-08");

        assertThat(titularDelCupo(e.cupo())).isEqualTo(e.saliente());
        assertThat(dslFixtura.fetchValue("SELECT estado FROM grupos.acuerdo WHERE id = ?", acuerdo))
                .isEqualTo("APROBADO");
    }

    @Test
    @DisplayName("reintento de un traspaso ya hecho: contesta el mismo aunque se haya apagado despues")
    void apagadoElReintentoContesta() {
        Escenario e = escenarioConTurno();
        UUID acuerdo = acuerdoAprobado(e.grupo(), e.cupo(), e.entrante());
        UUID hecho = ejecutarConAcuerdo(e, acuerdo);

        assertThat(ejecutarConAcuerdo(apagado(), e, acuerdo)).isEqualTo(hecho);
    }

    private static CU64TraspasarCupo apagado() {
        return new CU64TraspasarCupo(
                new Datos(dsl),
                new TraspasoRepositorio(),
                new AcuerdoRepositorio(),
                new Outbox("grupos"),
                Reloj.delSistema(),
                new InterruptoresDeGrupos("false", "false"));
    }
}
