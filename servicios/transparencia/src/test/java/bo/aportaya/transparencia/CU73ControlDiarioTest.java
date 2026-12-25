package bo.aportaya.transparencia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.TransaccionAparte;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.transparencia.aplicacion.CU72SellarBloque.EntradaBloque;
import bo.aportaya.transparencia.aplicacion.CU72SellarBloque.Hecho;
import bo.aportaya.transparencia.aplicacion.CU73VerificarCadena;
import bo.aportaya.transparencia.infraestructura.CadenaRepositorio;
import bo.aportaya.transparencia.trabajos.ControlDiarioDeLasCadenas;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-73 · El control de todos los dias, contra PostgreSQL real y con el rol del servicio. */
class CU73ControlDiarioTest extends BaseDeTransparencia {

    private final SimpleMeterRegistry metricas = new SimpleMeterRegistry();

    private ControlDiarioDeLasCadenas control(UUID elQueFalla) {
        var cu73 =
                new CU73VerificarCadena(
                        new Datos(dsl), new CadenaRepositorio(), new Outbox("transparencia"), Reloj.delSistema()) {
                    @Override
                    public boolean controlar(UUID grupo, ContextoSesion ctx) {
                        if (grupo.equals(elQueFalla)) {
                            throw new IllegalStateException("sintetico: este grupo no se pudo leer");
                        }
                        return transaccion.execute(t -> super.controlar(grupo, ctx));
                    }
                };
        return new ControlDiarioDeLasCadenas(
                new Datos(dsl),
                new TransaccionAparte(transaccion.getTransactionManager()),
                new CadenaRepositorio(),
                cu73,
                Reloj.delSistema(),
                metricas);
    }

    private UUID grupoConHistoria() {
        UUID grupo = fixtura.grupo();
        OffsetDateTime hasta = OffsetDateTime.now(ZoneOffset.UTC).minusDays(1);
        transaccion.execute(t -> bloqueCU.sellar(
                new EntradaBloque(
                        grupo,
                        "CIERRE_PERIODO",
                        List.of(new Hecho("PAGO", UUID.randomUUID(), Map.of("monto", "500.00"), hasta)),
                        hasta.minusDays(30),
                        hasta,
                        0),
                contextoDeSistema()));
        return grupo;
    }

    private void alterar(UUID grupo) {
        dslFixtura.execute(
                "UPDATE transparencia.bloque_transparencia SET raiz_merkle = repeat('d', 64) WHERE grupo_id = ?",
                grupo);
    }

    private int avisosDeRotura(UUID grupo) {
        return dslFixtura
                .fetchOne(
                        "SELECT count(*)::int FROM transparencia.evento_dominio WHERE tipo = 'transparencia.cadena_rota' AND agregado_id = ?",
                        grupo)
                .get(0, Integer.class);
    }

    private double ultimoExito() {
        return metricas.get("aportaya.transparencia.control_de_cadenas.ultimo_exito_epoch_segundos")
                .gauge()
                .value();
    }

    @Test
    @DisplayName(
            "Dado un grupo cuya historia alguien alteró · Cuando corre el control diario · Entonces lo avisa sin que nadie haya consultado, y no figura como consulta pública")
    void encuentraLaAlterada() {
        UUID sana = grupoConHistoria();
        UUID alterada = grupoConHistoria();
        alterar(alterada);
        var control = control(null);
        assertThat(ultimoExito()).isNaN();

        control.correr();

        assertThat(avisosDeRotura(alterada)).isEqualTo(1);
        assertThat(avisosDeRotura(sana)).isZero();
        assertThat(ultimoExito()).isPositive();
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT count(*)::int FROM transparencia.verificacion_publica WHERE referencia_id IN (?, ?)",
                                sana,
                                alterada)
                        .get(0, Integer.class))
                .isZero();
    }

    @Test
    @DisplayName(
            "rechaza dar por buena una corrida incompleta: si un grupo falla sigue con los demás y no mueve el último éxito")
    void unoFalla() {
        UUID ilegible = grupoConHistoria();
        UUID alterada = grupoConHistoria();
        alterar(alterada);

        control(ilegible).correr();

        assertThat(avisosDeRotura(alterada)).isEqualTo(1);
        assertThat(ultimoExito()).isNaN();
    }
}
