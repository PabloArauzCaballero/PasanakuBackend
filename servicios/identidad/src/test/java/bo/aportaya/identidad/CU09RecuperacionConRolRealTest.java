package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.BitacoraDeCuenta;
import bo.aportaya.identidad.aplicacion.RecuperacionesDeAcceso;
import bo.aportaya.identidad.aplicacion.ReglasDeGobierno;
import bo.aportaya.identidad.dominio.puertos.EvidenciaDeStepUp;
import bo.aportaya.identidad.infraestructura.CredencialRepositorio;
import bo.aportaya.identidad.infraestructura.EvidenciaStepUpConsumidaRepositorio;
import bo.aportaya.identidad.infraestructura.RecuperacionesRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * B-03 · aprobar una recuperacion asistida (CU-09, ADR-038 §3) con el ROL REAL del servicio ({@code svc_identidad},
 * RLS forzada), no como el superusuario de las demas pruebas. El step-up del aprobador escribe en
 * {@code identidad.evidencia_step_up_consumida}: si ese INSERT corre sin el contexto de la sesion fijado, la politica de
 * fila lo rechaza con 42501 y el backoffice ve un 500 (el defecto de #555/#556). La base comun de CU-09 usa un doble
 * {@code (actor, evidencia, acto, recurso) -> true} que nunca escribe esa tabla, por eso no lo veia.
 *
 * <p><b>Doble declarado</b> (regla 65): solo la validacion de la FIRMA del JWT de step-up. La evidencia es el
 * {@code jti} en texto y el consumo va a la tabla real con {@link EvidenciaStepUpConsumidaRepositorio}.
 */
class CU09RecuperacionConRolRealTest extends BaseDeCuentaDeOperador {

    private RecuperacionesDeAcceso conConsumoReal;

    @BeforeEach
    void armarConConsumoReal() {
        Datos datos = new Datos(dsl);
        var consumidas = new EvidenciaStepUpConsumidaRepositorio(dsl);
        EvidenciaDeStepUp firmaDoble = (actor, evidencia, acto, recurso) -> consumidas.consumir(
                UUID.fromString(evidencia),
                actor,
                "ADMIN",
                OffsetDateTime.now(),
                OffsetDateTime.now().plusMinutes(5));
        conConsumoReal = new RecuperacionesDeAcceso(
                datos,
                new RecuperacionesRepositorio(),
                emisor,
                new BitacoraDeCuenta(new Outbox("identidad")),
                new ReglasDeGobierno(firmaDoble, datos),
                Reloj.delSistema(),
                new CredencialRepositorio(),
                Duration.ofHours(72),
                Duration.ofHours(24),
                Duration.ofDays(7),
                25,
                100,
                50);
    }

    @Test
    @DisplayName(
            "rls: con el rol real, aprobar consume la evidencia del aprobador y deja la solicitud APROBADA (sin 42501)")
    void apruebaConElRolReal() {
        UUID solicitud = abrirSolicitud(operadorConClaveInutilizable("+59176199901"));
        UUID aprobador = operadorConClaveInutilizable("+59176199902");
        UUID jti = UUID.randomUUID();

        aprobarComoServicio(solicitud, jti, comoOperador(aprobador));

        assertThat(estadoDeLaSolicitud(solicitud)).isEqualTo("APROBADA");
        assertThat(consumidas(jti)).isEqualTo(1);
    }

    @Test
    @DisplayName("rls: con el rol real, la misma evidencia en una segunda aprobacion se rechaza con AP-CU08-09")
    void laEvidenciaNoSeReusa() {
        UUID primera = abrirSolicitud(operadorConClaveInutilizable("+59176199903"));
        UUID segunda = abrirSolicitud(operadorConClaveInutilizable("+59176199904"));
        UUID aprobador = operadorConClaveInutilizable("+59176199905");
        UUID jti = UUID.randomUUID();
        aprobarComoServicio(primera, jti, comoOperador(aprobador));

        assertThatThrownBy(() -> aprobarComoServicio(segunda, jti, comoOperador(aprobador)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU08-09"));
        assertThat(estadoDeLaSolicitud(segunda)).isEqualTo("PENDIENTE");
    }

    @Test
    @DisplayName("rls: con el rol real, quien pidio no aprueba lo suyo (AP-CU09-09) y su evidencia no queda gastada")
    void laAutoaprobacionNoGastaLaEvidencia() {
        UUID titular = operadorConClaveInutilizable("+59176199906");
        UUID solicitud = abrirSolicitud(titular);
        UUID jti = UUID.randomUUID();

        assertThatThrownBy(() -> aprobarComoServicio(solicitud, jti, comoOperador(titular)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU09-09"));
        assertThat(estadoDeLaSolicitud(solicitud)).isEqualTo("PENDIENTE");
        assertThat(consumidas(jti)).isZero();
    }

    @Test
    @DisplayName(
            "rechaza · D9 fila 11: con el rol real, listar la bandeja deja 1 fila de rastro por titular y sin origen no lista")
    void listarDejaRastro() {
        UUID titular = operadorConClaveInutilizable("+59176199911");
        abrirSolicitud(titular);
        UUID lector = operadorConClaveInutilizable("+59176199912");

        var salida = transaccion.execute(estado -> {
            dsl.execute("SET LOCAL ROLE svc_identidad");
            return conConsumoReal.listar("PENDIENTE", 50, null, null, comoOperador(lector), "10.0.0.8");
        });

        assertThat(salida.getItems()).extracting(s -> s.getUsuarioId()).contains(titular);
        assertThat(((Number) dsl.fetchValue(
                                "SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ? AND usuario_afectado_id = ?",
                                lector,
                                titular))
                        .longValue())
                .isEqualTo(1);

        UUID otro = operadorConClaveInutilizable("+59176199913");
        assertThatThrownBy(() -> transaccion.execute(estado -> {
                    dsl.execute("SET LOCAL ROLE svc_identidad");
                    return conConsumoReal.listar("PENDIENTE", 50, null, null, comoOperador(otro), null);
                }))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(((Number) dsl.fetchValue(
                                "SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?",
                                otro))
                        .longValue())
                .isZero();
    }

    private void aprobarComoServicio(UUID solicitud, UUID jti, ContextoSesion ctx) {
        transaccion.execute(estado -> {
            dsl.execute("SET LOCAL ROLE svc_identidad");
            return conConsumoReal.aprobar(solicitud, "Verificado en persona con documento", jti.toString(), ctx);
        });
    }

    private int consumidas(UUID jti) {
        return (Integer)
                dsl.fetchValue("SELECT count(*)::int FROM identidad.evidencia_step_up_consumida WHERE jti = ?", jti);
    }

    @Test
    @DisplayName(
            "rls: con el rol real, rechazar deja la solicitud RECHAZADA y quien pidio no rechaza lo suyo (AP-CU09-09)")
    void rechazaConElRolReal() {
        UUID titular = operadorConClaveInutilizable("+59176199921");
        UUID solicitud = abrirSolicitud(titular);

        assertThatThrownBy(() -> transaccion.execute(
                        e -> conConsumoReal.rechazar(solicitud, "Me arrepenti", comoOperador(titular))))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU09-09"));
        assertThat(estadoDeLaSolicitud(solicitud)).isEqualTo("PENDIENTE");

        UUID revisor = operadorConClaveInutilizable("+59176199922");
        transaccion.execute(e -> conConsumoReal.rechazar(solicitud, "No se pudo verificar", comoOperador(revisor)));
        assertThat(estadoDeLaSolicitud(solicitud)).isEqualTo("RECHAZADA");
    }
}
