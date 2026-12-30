package bo.aportaya.kyc;

import static bo.aportaya.kyc.ExpedientesDePrueba.aviso;
import static bo.aportaya.kyc.ExpedientesDePrueba.clave;
import static bo.aportaya.kyc.ExpedientesDePrueba.contexto;
import static bo.aportaya.kyc.ExpedientesDePrueba.expedienteCompleto;
import static bo.aportaya.kyc.ExpedientesDePrueba.persona;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import bo.aportaya.kyc.aplicacion.AvisoDeVerificacionIniciada;
import bo.aportaya.kyc.aplicacion.CU02PedirNivelCompleto;
import bo.aportaya.kyc.aplicacion.CU02RevisarExpediente;
import bo.aportaya.kyc.aplicacion.LecturasDelExpediente;
import bo.aportaya.kyc.dominio.NivelCompleto;
import bo.aportaya.kyc.dominio.NivelCompleto.Situacion;
import bo.aportaya.kyc.infraestructura.NivelCompletoRepositorio;
import bo.aportaya.kyc.infraestructura.RegistroDeAccesoRepositorio;
import bo.aportaya.kyc.infraestructura.RegistroRepositorio;
import bo.aportaya.kyc.infraestructura.RevisionRepositorio;
import bo.aportaya.plataforma.archivos.AlmacenDeArchivos;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** CU-02 · pedir el nivel mas alto, con el rol real del servicio. */
class CUNivelCompletoTest {

    private static DSLContext dsl;
    private static DSLContext fixtura;
    private static TransactionTemplate tx;

    @BeforeAll
    static void armar() {
        DataSource fuente = ComoElServicio.conRol("svc_kyc");
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        fixtura = DSL.using(ComoElServicio.dueno(), SQLDialect.POSTGRES);
        tx = new TransactionTemplate(TransaccionesDePrueba.gestor(fuente));
        ExpedientesDePrueba.usar(fixtura);
    }

    private static CU02PedirNivelCompleto caso(boolean habilitado) {
        var datos = new Datos(dsl);
        var reloj = Reloj.delSistema();
        return new CU02PedirNivelCompleto(
                datos,
                new RegistroRepositorio(),
                new NivelCompletoRepositorio(),
                new RevisionRepositorio(),
                new LecturasDelExpediente(
                        new RevisionRepositorio(),
                        new RegistroRepositorio(),
                        new RegistroDeAccesoRepositorio(),
                        datos,
                        reloj),
                new AvisoDeVerificacionIniciada(new Outbox("kyc")),
                reloj,
                habilitado);
    }

    private static NivelCompleto pedir(boolean habilitado, UUID usuario) {
        return tx.execute(t -> caso(habilitado).pedir(usuario, UUID.randomUUID().toString()));
    }

    private static NivelCompleto consultar(boolean habilitado, UUID usuario) {
        return tx.execute(t -> caso(habilitado)
                .consultar(usuario, "192.0.2.10", UUID.randomUUID().toString()));
    }

    private static UUID verificada(String vencimiento) {
        UUID usuario = persona();
        UUID base = expedienteCompleto(usuario, vencimiento);
        fixtura.execute(
                """
                        UPDATE kyc.verificacion_kyc SET estado = 'APROBADA', revisada_por = ?, resuelta_en = now(),
                        iniciada_en = now() - interval '1 day' WHERE id = ?
                        """,
                UUID.randomUUID(),
                base);
        fixtura.execute("UPDATE kyc.documento_identidad SET estado = 'APROBADA' WHERE usuario_id = ?", usuario);
        return usuario;
    }

    private static void conPruebaDeVida(UUID usuario, UUID verificacion) {
        fixtura.execute(
                """
                        UPDATE kyc.verificacion_kyc SET url_selfie = ?, url_perfil_izquierdo = ?, url_perfil_derecho = ?
                        WHERE id = ?
                        """,
                clave(usuario, "selfie"),
                clave(usuario, "perfil-izquierdo"),
                clave(usuario, "perfil-derecho"),
                verificacion);
    }

    private static void decidir(UUID verificacion, String decision, UUID revisor) {
        var titulares = new TitularesEnMemoria();
        CU02RevisarExpediente revision =
                CU02RevisionTest.caso(dsl, titulares, mock(AlmacenDeArchivos.class), Reloj.delSistema());
        tx.executeWithoutResult(t -> revision.resolver(verificacion, decision, "no se ve la cara", contexto(revisor)));
    }

    private static int pedidos(UUID usuario) {
        return fixtura.fetchOne(
                        """
                                SELECT count(*)::int FROM kyc.verificacion_kyc WHERE usuario_id = ?
                                AND nivel_solicitado = 'AVANZADO'
                                """,
                        usuario)
                .get(0, Integer.class);
    }

    private static boolean baseVigente(UUID usuario) {
        return tx.execute(t -> new Datos(dsl).conContexto(contexto(UUID.randomUUID()), d -> !new RegistroRepositorio()
                .aprobadasVigentes(
                        d, java.util.List.of(usuario), Reloj.delSistema().hoy())
                .isEmpty()));
    }

    private static void esCodigo(Runnable accion, String codigo) {
        assertThatThrownBy(accion::run).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().toString())
                .contains(codigo));
    }

    @Test
    void apagadoNoOfreceNiEscribe() {
        UUID usuario = verificada("2099-01-01");
        assertThat(consultar(false, usuario).situacion()).isEqualTo(Situacion.NO_DISPONIBLE);
        esCodigo(() -> pedir(false, usuario), "20");
        assertThat(pedidos(usuario)).isZero();
    }

    @Test
    void sinIdentidadAprobadaOConDocumentoVencidoNoSePide() {
        UUID sinNada = persona();
        UUID vencida = verificada("2020-01-01");
        for (UUID usuario : new UUID[] {sinNada, vencida}) {
            assertThat(consultar(true, usuario).situacion()).isEqualTo(Situacion.REQUIERE_VERIFICACION);
            esCodigo(() -> pedir(true, usuario), "21");
            assertThat(pedidos(usuario)).isZero();
        }
    }

    @Test
    void pedirDosVecesAbreUnSoloPedidoYNoQuitaLaVerificacionBase() {
        UUID usuario = verificada("2099-01-01");
        assertThat(consultar(true, usuario).situacion()).isEqualTo(Situacion.DISPONIBLE);
        NivelCompleto primero = pedir(true, usuario);
        NivelCompleto segundo = pedir(true, usuario);
        assertThat(primero.situacion()).isEqualTo(Situacion.EN_REVISION);
        assertThat(segundo.verificacionId()).isEqualTo(primero.verificacionId());
        assertThat(primero.fotos()).containsExactly("ANVERSO", "REVERSO");
        assertThat(pedidos(usuario)).isEqualTo(1);
        assertThat(baseVigente(usuario)).isTrue();
    }

    @Test
    void noSeApruebaSinPruebaDeVidaNueva() {
        UUID usuario = verificada("2099-01-01");
        UUID pedido = pedir(true, usuario).verificacionId();
        esCodigo(() -> decidir(pedido, "APROBAR", persona()), "09");
    }

    @Test
    void nadieDecideSuPropioExpediente() {
        UUID usuario = verificada("2099-01-01");
        UUID pedido = pedir(true, usuario).verificacionId();
        conPruebaDeVida(usuario, pedido);
        esCodigo(() -> decidir(pedido, "APROBAR", usuario), "22");
    }

    @Test
    void aprobadoPorOtraPersonaAvisaElNivelCompleto() {
        UUID usuario = verificada("2099-01-01");
        UUID pedido = pedir(true, usuario).verificacionId();
        conPruebaDeVida(usuario, pedido);
        decidir(pedido, "APROBAR", persona());
        assertThat(aviso(pedido)).contains("\"nivelKyc\": \"COMPLETO\"");
        assertThat(consultar(true, usuario).situacion()).isEqualTo(Situacion.APROBADA);
        assertThat(pedir(true, usuario).verificacionId()).isEqualTo(pedido);
    }

    @Test
    void rechazadoConservaLaBaseYSePuedeVolverAPedir() {
        UUID usuario = verificada("2099-01-01");
        UUID pedido = pedir(true, usuario).verificacionId();
        decidir(pedido, "RECHAZAR", persona());
        NivelCompleto despues = consultar(true, usuario);
        assertThat(despues.situacion()).isEqualTo(Situacion.RECHAZADA);
        assertThat(despues.motivoRechazo()).isEqualTo("no se ve la cara");
        assertThat(baseVigente(usuario)).isTrue();
        assertThat(pedir(true, usuario).verificacionId()).isNotEqualTo(pedido);
    }

    @Test
    void laVerificacionAutomaticaNuncaDecideElPedido() {
        UUID usuario = verificada("2099-01-01");
        UUID pedido = pedir(true, usuario).verificacionId();
        conPruebaDeVida(usuario, pedido);
        var verificador = mock(bo.aportaya.kyc.dominio.puertos.VerificadorDeIdentidad.class);
        var datos = new Datos(dsl);
        var automatica = new bo.aportaya.kyc.aplicacion.VerificacionAutomatica(
                verificador,
                CU02RevisionTest.caso(dsl, new TitularesEnMemoria(), mock(AlmacenDeArchivos.class), Reloj.delSistema()),
                new RevisionRepositorio(),
                datos,
                new Outbox("kyc"),
                tx,
                Reloj.delSistema());
        assertThat(automatica.alCompletarse(usuario, UUID.randomUUID().toString()))
                .isEqualTo(bo.aportaya.kyc.aplicacion.VerificacionAutomatica.Destino.SIN_ACCION);
        org.mockito.Mockito.verifyNoInteractions(verificador);
        assertThat(consultar(true, usuario).situacion()).isEqualTo(Situacion.EN_REVISION);
    }

    private static String documentoDe(UUID usuario) {
        return fixtura.fetchOne(
                        """
                        SELECT concat_ws('|', fecha_expiracion, url_anverso, url_reverso, hash_archivo)
                          FROM kyc.documento_identidad WHERE usuario_id = ?
                        """,
                        usuario)
                .get(0, String.class);
    }

    private static void subir(UUID usuario, bo.aportaya.kyc.aplicacion.CU02GuardarFotoDelExpediente.Cara cara) {
        var anotar = new bo.aportaya.kyc.aplicacion.AnotarFotoEnExpediente(
                new bo.aportaya.kyc.infraestructura.ExpedienteRepositorio(), new Datos(dsl));
        var archivo = new bo.aportaya.plataforma.archivos.ArchivoGuardado(
                bo.aportaya.plataforma.archivos.ClaveObjeto.de(clave(usuario, "otra")),
                "a".repeat(64),
                "image/jpeg",
                10);
        tx.executeWithoutResult(
                t -> anotar.ejecutar(usuario, cara, archivo, UUID.randomUUID().toString()));
    }

    @Test
    void conElPedidoAbiertoNoSeCambiaLaFechaDelDocumentoAprobado() {
        UUID usuario = verificada("2099-01-01");
        pedir(true, usuario);
        String antes = documentoDe(usuario);
        var fechas = new bo.aportaya.kyc.infraestructura.FechaDeExpiracionRepositorio();
        assertThatThrownBy(() -> tx.executeWithoutResult(t -> new Datos(dsl).conContexto(contexto(usuario), d -> {
                    fechas.actualizarFechaExpiracion(d, usuario, java.time.LocalDate.of(2150, 1, 1));
                    return null;
                })))
                .isInstanceOf(ErrorDeNegocio.class);
        assertThat(documentoDe(usuario)).isEqualTo(antes);
    }

    @Test
    void conElPedidoAbiertoNoSeReemplazaElCarnetAprobado() {
        UUID usuario = verificada("2099-01-01");
        pedir(true, usuario);
        String antes = documentoDe(usuario);
        for (var cara : new bo.aportaya.kyc.aplicacion.CU02GuardarFotoDelExpediente.Cara[] {
            bo.aportaya.kyc.aplicacion.CU02GuardarFotoDelExpediente.Cara.ANVERSO,
            bo.aportaya.kyc.aplicacion.CU02GuardarFotoDelExpediente.Cara.REVERSO
        }) {
            assertThatThrownBy(() -> subir(usuario, cara))
                    .isInstanceOf(bo.aportaya.plataforma.dominio.ConflictoDeEstado.class);
        }
        assertThat(documentoDe(usuario)).isEqualTo(antes);
        for (var cara : new bo.aportaya.kyc.aplicacion.CU02GuardarFotoDelExpediente.Cara[] {
            bo.aportaya.kyc.aplicacion.CU02GuardarFotoDelExpediente.Cara.SELFIE,
            bo.aportaya.kyc.aplicacion.CU02GuardarFotoDelExpediente.Cara.PERFIL_IZQUIERDO,
            bo.aportaya.kyc.aplicacion.CU02GuardarFotoDelExpediente.Cara.PERFIL_DERECHO
        }) {
            subir(usuario, cara);
        }
        assertThat(consultar(true, usuario).fotos()).hasSize(5);
    }
}
