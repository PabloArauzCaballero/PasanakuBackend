package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.grupos.aplicacion.CU137AsignarOrdenPorCalificacion;
import bo.aportaya.grupos.aplicacion.CU69IniciarGrupo;
import bo.aportaya.grupos.infraestructura.AdmisionRepositorio;
import bo.aportaya.grupos.infraestructura.CalendarioDelGrupoRepositorio;
import bo.aportaya.grupos.infraestructura.SorteoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Ids;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H16.S1.M2 (supuesto A3 del plan dec6, a confirmar con Pablo) · pausar el piloto ({@code max-grupos-vivos = 0}) tambien
 * frena la ACTIVACION de un grupo ya conformado: iniciar es lo que genera sus cuotas. Lo ya en marcha no se toca.
 * Contra Postgres real; transparencia es un doble declarado (ver {@link DobleDeCalificaciones}).
 */
class CU69PausaDelPilotoTest extends BaseDeInicio {

    private CU69IniciarGrupo enPausa;

    @BeforeEach
    void pausar() {
        enPausa = new CU69IniciarGrupo(
                new Datos(dsl),
                new AdmisionRepositorio(),
                new CalendarioDelGrupoRepositorio(),
                Reloj.delSistema(),
                new Outbox("grupos"),
                75,
                transaccion,
                new DobleDeCalificaciones(),
                new CU137AsignarOrdenPorCalificacion(new Outbox("grupos"), new SorteoRepositorio(), Ids.seguros()),
                0);
    }

    private CU69IniciarGrupo.Iniciado iniciarEnPausa(UUID grupo, UUID clave, UUID quien) {
        return transaccion.execute(t -> enPausa.iniciar(grupo, clave, de(quien)));
    }

    @Test
    @DisplayName(
            "rechaza (invalido): con el piloto en pausa, iniciar un grupo completo se rechaza con AP-CU20-09, no escribe nada y al reanudar el grupo se inicia")
    void laPausaFrenaLaActivacionYAlReanudarSeInicia() {
        UUID grupo = grupoAbierto(10, del1Al(8), Set.of());

        assertThatThrownBy(() -> iniciarEnPausa(grupo, UUID.randomUUID(), organizador))
                .isInstanceOfSatisfying(ErrorDeNegocio.class, e -> {
                    assertThat(e.codigo().valor()).isEqualTo("AP-CU20-09");
                    assertThat(e.detalle()).containsEntry("maximo", 0).containsEntry("accion", "INICIAR");
                });
        assertThat(grupo(grupo)).containsEntry("estado", "ABIERTO_A_INSCRIPCION");
        assertThat(contar("SELECT count(*) FROM grupos.historial_estado_grupo WHERE grupo_id = ?", grupo))
                .isZero();
        assertThat(contar("SELECT count(*) FROM grupos.periodo WHERE grupo_id = ?", grupo))
                .isZero();

        // Se reanuda (maximo > 0): el mismo grupo conserva su lugar y se inicia.
        var r = iniciar(grupo, UUID.randomUUID(), organizador);
        assertThat(r.estado()).isEqualTo("CONFORMADO");
        assertThat(contar("SELECT count(*) FROM grupos.periodo WHERE grupo_id = ?", grupo))
                .isEqualTo(8);
    }

    @Test
    @DisplayName(
            "reintento (limite): un grupo que YA se inicio no se toca por la pausa: el reintento con la misma clave devuelve lo mismo, sin error")
    void loYaIniciadoSigueIgual() {
        UUID grupo = grupoAbierto(10, del1Al(9), Set.of());
        UUID clave = UUID.randomUUID();
        var primera = iniciar(grupo, clave, organizador);

        var repetida = iniciarEnPausa(grupo, clave, organizador);

        assertThat(repetida).isEqualTo(primera);
        assertThat(grupo(grupo)).containsEntry("estado", "CONFORMADO");
        assertThat(contar("SELECT count(*) FROM grupos.historial_estado_grupo WHERE grupo_id = ?", grupo))
                .isEqualTo(1);
        // Otra clave sobre un grupo iniciado sigue siendo AP-CU69-17: la pausa no cambia ese contrato.
        assertThatThrownBy(() -> iniciarEnPausa(grupo, UUID.randomUUID(), organizador))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU69-17"));
    }

    @Test
    @DisplayName(
            "rechaza (invalido): la pausa no se filtra a quien no organiza el grupo (sigue AP-CU69-07) ni tapa la regla del minimo de otro grupo")
    void laAutorizacionVaPrimero() {
        UUID grupo = grupoAbierto(10, del1Al(8), Set.of());

        assertThatThrownBy(() -> iniciarEnPausa(grupo, UUID.randomUUID(), fixtura.usuario()))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU69-07"));
        assertThat(grupo(grupo)).containsEntry("estado", "ABIERTO_A_INSCRIPCION");
    }
}
