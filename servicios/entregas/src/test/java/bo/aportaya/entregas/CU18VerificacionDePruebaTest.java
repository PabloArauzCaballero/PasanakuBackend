package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino.EntradaRegistro;
import bo.aportaya.entregas.aplicacion.ConsultarMiCuentaDeCobro;
import bo.aportaya.entregas.aplicacion.VerificacionDeCuentaDePrueba;
import bo.aportaya.entregas.dominio.puertos.VerificadorDeCuentaDePrueba;
import bo.aportaya.entregas.infraestructura.CuentaDestinoRepositorio;
import bo.aportaya.entregas.infraestructura.LecturaDelBeneficiarioRepositorio;
import bo.aportaya.entregas.infraestructura.VerificadorDeCuentaLocal;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * CORR-A H2 · la validacion SIMULADA de la cuenta de cobro (solo TEST) y su lectura enmascarada para el perfil,
 * contra PostgreSQL real. El doble es el que se despliega en TEST ({@link VerificadorDeCuentaLocal}), no un mock.
 */
class CU18VerificacionDePruebaTest extends BaseDeEntregas {

    private static final String NOMBRE = "Maria Fernanda Quispe";
    private static final String DOCUMENTO = "8123456";

    private VerificacionDeCuentaDePrueba prueba;
    private ConsultarMiCuentaDeCobro lectura;

    @BeforeEach
    void preparar() {
        var beans = new StaticListableBeanFactory();
        beans.addBean("verificador", new VerificadorDeCuentaLocal("0000"));
        prueba = new VerificacionDeCuentaDePrueba(
                new Datos(dsl),
                new CuentaDestinoRepositorio(),
                Reloj.delSistema(),
                ENFRIAMIENTO,
                beans.getBeanProvider(VerificadorDeCuentaDePrueba.class));
        lectura = new ConsultarMiCuentaDeCobro(
                new Datos(dsl), new LecturaDelBeneficiarioRepositorio(), Reloj.delSistema());
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private UUID registrar(ContextoSesion ctx, String numero) {
        return transaccion
                .execute(t -> cuentaCU.registrar(
                        new EntradaRegistro(
                                "AHORRO", "Banco de Prueba", numero, NOMBRE, DOCUMENTO, NOMBRE, DOCUMENTO, "BOB"),
                        ctx))
                .cuentaId();
    }

    @Test
    @DisplayName(
            "Dada una cuenta destino PENDIENTE en un ambiente de prueba · Cuando su titular la valida de forma simulada · Entonces la cuenta queda VERIFICADA y principal con el fin del enfriamiento guardado · Y no se escribe ninguna decisión de operador")
    void verificaConEnfriamiento() {
        UUID usuario = fixtura.usuario();
        var ctx = contextoDe(usuario);
        UUID cuenta = registrar(ctx, "4012345678");

        var antes = OffsetDateTime.now();
        var salida = transaccion.execute(t -> prueba.verificar(cuenta, ctx));

        assertThat(salida.estado()).isEqualTo("VERIFICADA");
        assertThat(salida.esNueva()).isTrue();
        assertThat(salida.disponibleDesde())
                .isAfterOrEqualTo(antes.plus(ENFRIAMIENTO).minus(Duration.ofMinutes(1)));
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM entregas.cuenta_bancaria_beneficiario
                         WHERE id = ? AND estado_verificacion = 'VERIFICADA' AND es_principal
                           AND bloqueada_hasta > now() + interval '23 hours' AND verificacion_ref LIKE 'PRUEBA:%'
                        """,
                        cuenta))
                .isEqualTo(1);
        // La decision de un operador (P-25) es otra cosa: la prueba no la escribe.
        assertThat(contar(
                        "SELECT count(*)::int FROM entregas.verificacion_cuenta_destino WHERE cuenta_destino_id = ?",
                        cuenta))
                .isZero();
        assertThat(contar(
                        "SELECT count(*)::int FROM comun.bitacora_evento WHERE entidad_id = ? AND accion = 'CAMBIO_ESTADO'",
                        cuenta))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una cuenta ya validada de forma simulada · Cuando su titular la vuelve a validar · Entonces se devuelve el estado guardado sin una segunda fila en la bitácora")
    void idempotente() {
        UUID usuario = fixtura.usuario();
        var ctx = contextoDe(usuario);
        UUID cuenta = registrar(ctx, "4012345679");

        var primera = transaccion.execute(t -> prueba.verificar(cuenta, ctx));
        var segunda = transaccion.execute(t -> prueba.verificar(cuenta, ctx));

        assertThat(primera.esNueva()).isTrue();
        assertThat(segunda.esNueva()).isFalse();
        assertThat(segunda.estado()).isEqualTo("VERIFICADA");
        assertThat(segunda.disponibleDesde()).isEqualTo(primera.disponibleDesde());
        assertThat(contar("SELECT count(*)::int FROM comun.bitacora_evento WHERE entidad_id = ?", cuenta))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una cuenta principal verificada · Cuando su titular registra otra y la valida de forma simulada · Entonces la nueva queda como única principal y espera su propio enfriamiento")
    void cambioConEspera() {
        UUID usuario = fixtura.usuario();
        var ctx = contextoDe(usuario);
        UUID vieja = registrar(ctx, "4012345680");
        transaccion.execute(t -> prueba.verificar(vieja, ctx));
        UUID nueva = registrar(ctx, "4012345681");

        var salida = transaccion.execute(t -> prueba.verificar(nueva, ctx));
        var vista = transaccion.execute(t -> lectura.ver("127.0.0.1", ctx)).orElseThrow();

        assertThat(salida.estado()).isEqualTo("VERIFICADA");
        assertThat(vista.id()).isEqualTo(nueva);
        assertThat(vista.bloqueadaHasta()).isEqualTo(salida.disponibleDesde());
        assertThat(contar(
                        "SELECT count(*)::int FROM entregas.cuenta_bancaria_beneficiario WHERE usuario_id = ? AND es_principal",
                        usuario))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una cuenta destino PENDIENTE cuyo número termina en la terminación rechazada del doble · Cuando su titular la valida de forma simulada · Entonces la cuenta queda RECHAZADA sin enfriamiento y no es principal")
    void rechazada() {
        UUID usuario = fixtura.usuario();
        var ctx = contextoDe(usuario);
        UUID cuenta = registrar(ctx, "4012340000");

        var salida = transaccion.execute(t -> prueba.verificar(cuenta, ctx));

        assertThat(salida.estado()).isEqualTo("RECHAZADA");
        assertThat(salida.disponibleDesde()).isNull();
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM entregas.cuenta_bancaria_beneficiario
                         WHERE id = ? AND estado_verificacion = 'RECHAZADA' AND bloqueada_hasta IS NULL
                        """,
                        cuenta))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza la validación simulada de una cuenta ajena y la cuenta sigue PENDIENTE")
    void otraPersona() {
        UUID duena = fixtura.usuario();
        UUID cuenta = registrar(contextoDe(duena), "4012345682");
        var ajena = contextoDe(fixtura.usuario());

        assertThatThrownBy(() -> transaccion.execute(t -> prueba.verificar(cuenta, ajena)))
                .isInstanceOf(ErrorDeNegocio.class);
        assertThat(contar(
                        "SELECT count(*)::int FROM entregas.cuenta_bancaria_beneficiario WHERE id = ? AND estado_verificacion = 'PENDIENTE'",
                        cuenta))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un usuario con una cuenta destino registrada · Cuando consulta su cuenta de cobro desde el perfil · Entonces ve solo el número enmascarado · Y la lectura queda registrada")
    void lecturaEnmascaradaConRastro() {
        UUID usuario = fixtura.usuario();
        var ctx = contextoDe(usuario);
        String numero = "4012345683";
        registrar(ctx, numero);

        var vista = transaccion.execute(t -> lectura.ver("127.0.0.1", ctx)).orElseThrow();

        assertThat(vista.numeroEnmascarado()).endsWith("5683").doesNotContain(numero);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM comun.registro_acceso_datos
                         WHERE usuario_consultor_id = ? AND tipo_dato = 'CUENTA_BANCARIA' AND operacion = 'LECTURA'
                        """,
                        usuario))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "concurrencia: dos validaciones simultaneas del mismo titular no terminan en error y dejan una principal")
    void concurrencia() throws Exception {
        UUID usuario = fixtura.usuario();
        var ctx = contextoDe(usuario);
        UUID una = registrar(ctx, "4012345690");
        UUID otra = registrar(ctx, "4012345691");
        var arranque = new java.util.concurrent.CountDownLatch(1);
        var hilos = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var a = hilos.submit(() -> {
                arranque.await();
                return transaccion.execute(t -> prueba.verificar(una, ctx));
            });
            var b = hilos.submit(() -> {
                arranque.await();
                return transaccion.execute(t -> prueba.verificar(otra, ctx));
            });
            arranque.countDown();
            assertThat(a.get(60, java.util.concurrent.TimeUnit.SECONDS).estado())
                    .isEqualTo("VERIFICADA");
            assertThat(b.get(60, java.util.concurrent.TimeUnit.SECONDS).estado())
                    .isEqualTo("VERIFICADA");
        } finally {
            hilos.shutdownNow();
        }
        assertThat(contar(
                        "SELECT count(*)::int FROM entregas.cuenta_bancaria_beneficiario WHERE usuario_id = ? AND es_principal",
                        usuario))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza la validación simulada donde no existe el doble de prueba")
    void sinDoble() {
        var sinNada = new VerificacionDeCuentaDePrueba(
                new Datos(dsl),
                new CuentaDestinoRepositorio(),
                Reloj.delSistema(),
                ENFRIAMIENTO,
                new StaticListableBeanFactory().getBeanProvider(VerificadorDeCuentaDePrueba.class));
        assertThat(sinNada.disponible()).isFalse();
    }
}
