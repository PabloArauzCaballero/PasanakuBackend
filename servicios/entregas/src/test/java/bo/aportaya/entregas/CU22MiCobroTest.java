package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino.EntradaRegistro;
import bo.aportaya.entregas.aplicacion.CU22EntregarPozoCompleto;
import bo.aportaya.entregas.aplicacion.ConsultarMiCobro;
import bo.aportaya.entregas.aplicacion.LecturaDeMiCobro;
import bo.aportaya.entregas.dominio.puertos.ParticipacionEnGrupo;
import bo.aportaya.entregas.dominio.puertos.RecaudoDelPozo;
import bo.aportaya.entregas.infraestructura.LecturaDeEntregasRepositorio;
import bo.aportaya.entregas.infraestructura.LecturaDelBeneficiarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * B-34 (EJEC10) · {@code GET /entregas/mi-cobro} contra la base real con el ROL REAL {@code svc_entregas}: el
 * beneficiario ve SOLO su entrega y SU cuenta, y la lectura deja rastro. Doble declarado (regla 65): solo
 * {@code grupos} ({@link ParticipacionEnGrupo}), cuyo adaptador real se prueba en {@code ParticipacionPorHttpTest}.
 */
class CU22MiCobroTest extends BaseDeEntregas {

    /** El doble de grupos: lo que responde para la proxima consulta (vacio = no respondio). */
    private static Optional<ParticipacionEnGrupo.Respuesta> respuestaDeGrupos = Optional.empty();

    private static ConsultarMiCobro miCobro;

    @BeforeAll
    static void armar() {
        miCobro = new ConsultarMiCobro(
                grupoId -> respuestaDeGrupos,
                new LecturaDeMiCobro(
                        new Datos(dsl),
                        new LecturaDelBeneficiarioRepositorio(),
                        new LecturaDeEntregasRepositorio(),
                        Reloj.delSistema()));
    }

    @AfterEach
    void limpiar() {
        respuestaDeGrupos = Optional.empty();
        fixtura.limpiar();
    }

    private static <T> T comoServicio(Supplier<T> acto) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_entregas");
            return acto.get();
        });
    }

    private static ContextoSesion de(UUID usuario) {
        return ContextoSesion.de(
                usuario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    private record Cobro(UUID usuario, FixturaDeEntregas.Escenario e, UUID entregaId) {}

    /** Un beneficiario con su cuenta verificada y su entrega fondeada (6000 BOB). */
    private Cobro cobroFondeado(boolean conCuenta) {
        UUID usuario = fixtura.usuario();
        var e = fixtura.escenario(usuario);
        if (conCuenta) {
            var cuenta = comoServicio(() -> cuentaCU.registrar(
                    new EntradaRegistro(
                            "AHORRO",
                            "Banco",
                            "4077788899",
                            "Titular Sintetico",
                            "5123456",
                            "Titular Sintetico",
                            "5123456",
                            "BOB"),
                    de(usuario)));
            fixtura.verificadaPorElVerificador(cuenta.cuentaId());
        }
        aportesDoble.responde(new RecaudoDelPozo.Recaudo(
                e.periodoId(),
                e.grupoId(),
                OffsetDateTime.now(),
                Dinero.de("6000.00", Moneda.BOB),
                Dinero.de("6000.00", Moneda.BOB),
                Dinero.de("0.00", Moneda.BOB)));
        UUID entregaId = comoServicio(() -> pozoCU.fondear(
                        new CU22EntregarPozoCompleto.Entrada(
                                e.grupoId(),
                                e.periodoId(),
                                e.turnoId(),
                                e.cupoId(),
                                e.participanteId(),
                                "TRANSFERENCIA_BANCARIA",
                                LocalDate.now().plusDays(3),
                                "fondeo-" + e.turnoId()),
                        ContextoSesion.de(
                                fixtura.usuario(),
                                "BACKOFFICE",
                                new Traza(UUID.randomUUID().toString()))))
                .entregaId();
        return new Cobro(usuario, e, entregaId);
    }

    private int lecturasDe(UUID usuario) {
        return dslFixtura.fetchValue(
                                """
                SELECT count(*)::int FROM comun.registro_acceso_datos
                 WHERE usuario_consultor_id = ? AND usuario_afectado_id = usuario_consultor_id AND operacion = 'LECTURA'""",
                                usuario)
                        instanceof Integer n
                ? n
                : -1;
    }

    private void falla(UUID usuario, UUID grupoId, String codigo) {
        assertThatThrownBy(() -> comoServicio(() -> miCobro.ver(grupoId, "127.0.0.1", de(usuario))))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        x -> assertThat(x.codigo().valor()).isEqualTo(codigo));
    }

    @Test
    @DisplayName(
            "Dado un beneficiario con su entrega de Bs 6.000 programada y su cuenta destino verificada · Cuando consulta su cobro en el grupo · Entonces ve el estado, el bruto, las deducciones, el neto, la moneda y la fecha prevista · Y su cuenta aparece solo enmascarada · Y la lectura queda registrada a su nombre")
    void veLoSuyo() {
        Cobro c = cobroFondeado(true);
        respuestaDeGrupos = Optional.of(new ParticipacionEnGrupo.Respuesta(true, c.e().participanteId()));

        var v = comoServicio(() -> miCobro.ver(c.e().grupoId(), "127.0.0.1", de(c.usuario())));

        var entrega = v.entrega().orElseThrow();
        assertThat(entrega.id()).isEqualTo(c.entregaId());
        assertThat(entrega.estado()).isEqualTo("PROGRAMADA");
        assertThat(entrega.bruto()).isEqualByComparingTo("6000.00");
        assertThat(entrega.neto()).isEqualByComparingTo("6000.00");
        assertThat(entrega.totalDeducciones()).isEqualByComparingTo("0.00");
        assertThat(entrega.moneda()).isEqualTo("BOB");
        assertThat(entrega.fechaProgramada()).isEqualTo(LocalDate.now().plusDays(3));
        assertThat(v.deducciones()).isEmpty();
        var cuenta = v.cuenta().orElseThrow();
        assertThat(cuenta.numeroEnmascarado()).doesNotContain("4077788899").endsWith("8899");
        assertThat(lecturasDe(c.usuario()))
                .as("la lectura dejo rastro (90.2.7)")
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado otro integrante del mismo grupo · Cuando consulta su cobro · Entonces no ve la entrega ni la cuenta del beneficiario")
    void otroDelGrupoNoVeLoAjeno() {
        Cobro ajeno = cobroFondeado(true);
        var yo = fixtura.miembro(ajeno.e().grupoId());
        respuestaDeGrupos = Optional.of(new ParticipacionEnGrupo.Respuesta(true, yo.participanteId()));

        var v = comoServicio(() -> miCobro.ver(ajeno.e().grupoId(), "127.0.0.1", de(yo.usuarioId())));

        assertThat(v.entrega()).isEmpty();
        assertThat(v.cuenta()).as("la cuenta es del token, nunca de otro").isEmpty();
        assertThat(v.deducciones()).isEmpty();
    }

    @Test
    @DisplayName(
            "Dada una persona que no integra el grupo · Cuando consulta su cobro en ese grupo · Entonces se rechaza con AP-CU22-19 y no se lee nada")
    void noIntegra() {
        Cobro ajeno = cobroFondeado(true);
        UUID extrano = fixtura.usuario();
        respuestaDeGrupos = Optional.of(ParticipacionEnGrupo.Respuesta.noIntegra());

        falla(extrano, ajeno.e().grupoId(), "AP-CU22-19");
        assertThat(lecturasDe(extrano)).isZero();
    }

    @Test
    @DisplayName("rls · LIMITE · grupos no responde: AP-CU22-18 (falla cerrado), sin lectura ni rastro")
    void gruposCaido() {
        Cobro c = cobroFondeado(true);
        respuestaDeGrupos = Optional.empty();

        falla(c.usuario(), c.e().grupoId(), "AP-CU22-18");
        assertThat(lecturasDe(c.usuario())).isZero();
    }

    @Test
    @DisplayName(
            "rls · LIMITE · integra pero aun sin entrega ni cuenta: respuesta vacia y la lectura igual queda registrada")
    void sinEntregaTodavia() {
        UUID usuario = fixtura.usuario();
        var e = fixtura.escenario(usuario);
        respuestaDeGrupos = Optional.of(new ParticipacionEnGrupo.Respuesta(true, e.participanteId()));

        var v = comoServicio(() -> miCobro.ver(e.grupoId(), "127.0.0.1", de(usuario)));

        assertThat(v.entrega()).isEmpty();
        assertThat(v.cuenta()).isEmpty();
        assertThat(lecturasDe(usuario)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rls · INVALIDO · la politica del rastro propio no deja fabricar el acceso a datos de OTRO ni leer el registro")
    void rastroPropioNoSeFalsifica() {
        UUID yo = fixtura.usuario();
        UUID otro = fixtura.usuario();
        assertThatThrownBy(() -> comoServicio(() -> new Datos(dsl)
                        .conContexto(
                                de(yo),
                                d -> d.execute(
                                        """
                        INSERT INTO comun.registro_acceso_datos
                            (usuario_consultor_id, usuario_afectado_id, tipo_dato, operacion, justificacion,
                             cantidad_registros, fecha_hora)
                        VALUES (?, ?, 'HISTORIAL_PAGOS', 'LECTURA', 'rastro fabricado de otro', 1, now())""",
                                        yo,
                                        otro))))
                .hasMessageContaining("row-level security");
        // Leerlo ni siquiera llega a la politica: svc_entregas no tiene SELECT sobre el registro.
        assertThatThrownBy(() -> comoServicio(() ->
                        new Datos(dsl).conContexto(de(yo), d -> d.fetch("SELECT 1 FROM comun.registro_acceso_datos"))))
                .hasMessageContaining("permission denied");
    }

    private void ordenEn(Cobro c, String estado, UUID cuentaId) {
        fixtura.fueraDeEnfriamiento(cuentaId);
        dslFixtura.execute(
                """
                INSERT INTO entregas.orden_desembolso
                    (id, entrega_id, proveedor_id, cuenta_destino_id, monto, moneda, estado, glosa, clave_idempotencia)
                VALUES (gen_random_uuid(), ?, ?, ?, 6000.00, 'BOB', ?, 'envio de prueba', ?)""",
                c.entregaId(),
                fixtura.proveedor(),
                cuentaId,
                estado,
                "mi-cobro-" + UUID.randomUUID());
    }

    @Test
    @DisplayName(
            "Dado un envio que el banco rechazo · Cuando el beneficiario consulta su cobro · Entonces la lectura dice que cuenta fue rechazada")
    void envioRechazadoPorElBanco() {
        Cobro c = cobroFondeado(true);
        respuestaDeGrupos = Optional.of(new ParticipacionEnGrupo.Respuesta(true, c.e().participanteId()));
        UUID cuentaId = comoServicio(() -> miCobro.ver(c.e().grupoId(), "127.0.0.1", de(c.usuario())))
                .cuenta()
                .orElseThrow()
                .id();
        ordenEn(c, "RECHAZADA", cuentaId);

        var v = comoServicio(() -> miCobro.ver(c.e().grupoId(), "127.0.0.1", de(c.usuario())));

        assertThat(v.entrega().orElseThrow().cuentaRechazada()).isEqualTo(cuentaId);
    }

    @Test
    @DisplayName(
            "Dado un beneficiario sin rechazo, o con un envio posterior al rechazo · Cuando consulta su cobro · Entonces la lectura no dice que hubo rechazo")
    void sinRechazoVigente() {
        Cobro c = cobroFondeado(true);
        respuestaDeGrupos = Optional.of(new ParticipacionEnGrupo.Respuesta(true, c.e().participanteId()));
        var antes = comoServicio(() -> miCobro.ver(c.e().grupoId(), "127.0.0.1", de(c.usuario())));
        assertThat(antes.entrega().orElseThrow().cuentaRechazada()).isNull();

        UUID cuentaId = antes.cuenta().orElseThrow().id();
        ordenEn(c, "RECHAZADA", cuentaId);
        ordenEn(c, "CREADA", cuentaId);

        var v = comoServicio(() -> miCobro.ver(c.e().grupoId(), "127.0.0.1", de(c.usuario())));
        assertThat(v.entrega().orElseThrow().cuentaRechazada()).isNull();
    }
}
