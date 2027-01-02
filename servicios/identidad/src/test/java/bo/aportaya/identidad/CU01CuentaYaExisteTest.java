package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.AperturaDelAlta;
import bo.aportaya.identidad.aplicacion.CU01RegistrarUsuario;
import bo.aportaya.identidad.aplicacion.CU01RegistrarUsuario.EntradaRegistro;
import bo.aportaya.identidad.aplicacion.CU01RegistrarUsuario.SalidaRegistro;
import bo.aportaya.identidad.infraestructura.Argon2Hasheador;
import bo.aportaya.identidad.infraestructura.RegistroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Ids;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * F1.L4.M13 · SIN ENUMERACION DE CUENTAS en el alta (CU-01, AP-CU01-03).
 *
 * <p>Antes el alta decia CUAL dato ya tenia cuenta (telefono, correo o documento): un oraculo para enumerar personas. Ahora
 * un dato ya registrado recibe la MISMA respuesta que uno libre (mismo estado, misma forma, mismo margen de tiempo), no
 * se escribe nada de quien escribe, y el dueno recibe el aviso por su canal verificado, con tope por dia.
 */
class CU01CuentaYaExisteTest extends BaseDeCU01 {

    private static final String TIPO_AVISO = "identidad.aviso_de_acceso_solicitado";

    @Test
    @DisplayName(
            "Dado un telefono que ya tiene cuenta · Cuando otra persona se registra con ese telefono · Entonces recibe la respuesta de un alta libre, no se crea nada y el dueño recibe su aviso")
    void telefonoQueYaTieneCuenta() {
        var duenio = registrar("+59177000033", "3333331");
        var libre = registrar("+59177000034", "3333334");
        long usuariosAntes = usuariosTotales();
        long registradosAntes = eventosDeTipo("identidad.usuario_registrado");
        long avisosAntes = avisosDe(duenio.usuarioId());

        SalidaRegistro repetida = registrar("+59177000033", "3333332");

        assertThat(repetida.estado()).isEqualTo(libre.estado());
        assertThat(repetida.usuarioId()).isNotNull().isNotEqualTo(duenio.usuarioId());
        assertThat(existeUsuario(repetida.usuarioId()))
                .as("el id devuelto no existe: no se abrio nada")
                .isFalse();
        assertThat(usuariosTotales()).isEqualTo(usuariosAntes);
        assertThat(eventosDeTipo("identidad.usuario_registrado")).isEqualTo(registradosAntes);
        assertThat(avisosDe(duenio.usuarioId())).isEqualTo(avisosAntes + 1);
        assertThat(cargaDelUltimoAviso(duenio.usuarioId()))
                .contains("ALTA_CON_TUS_DATOS_INTENTADA")
                .doesNotContain("+59177000033", "3333332");
    }

    @Test
    @DisplayName(
            "Dado un correo que ya tiene cuenta · Cuando otra persona se registra con ese correo · Entonces recibe la respuesta de un alta libre y el dueño recibe su aviso")
    void correoQueYaTieneCuenta() {
        var primera = entrada("+59177000031", "3131313", true, true);
        SalidaRegistro duenio = transaccion.execute(
                e -> registrarUsuario.ejecutar(conCorreo(primera, "repetido@ejemplo.test"), contexto()));
        long usuariosAntes = usuariosTotales();
        long avisosAntes = avisosDe(duenio.usuarioId());

        var segunda = conCorreo(entrada("+59177000032", "3232323", true, true), "repetido@ejemplo.test");
        SalidaRegistro repetida = transaccion.execute(e -> registrarUsuario.ejecutar(segunda, contexto()));

        assertThat(repetida.estado()).isEqualTo(duenio.estado());
        assertThat(existeUsuario(repetida.usuarioId())).isFalse();
        assertThat(usuariosTotales()).isEqualTo(usuariosAntes);
        assertThat(avisosDe(duenio.usuarioId())).isEqualTo(avisosAntes + 1);
    }

    @Test
    @DisplayName(
            "Dado un documento que ya tiene cuenta · Cuando otra persona se registra con ese documento · Entonces recibe la respuesta de un alta libre y el dueño del documento recibe su aviso")
    void documentoQueYaTieneCuenta() {
        var duenio = registrar("+59177000035", "3535351");
        long usuariosAntes = usuariosTotales();
        long avisosAntes = avisosDe(duenio.usuarioId());

        SalidaRegistro repetida = registrar("+59177000036", "3535351");

        assertThat(repetida.estado()).isEqualTo(duenio.estado());
        assertThat(existeUsuario(repetida.usuarioId())).isFalse();
        assertThat(usuariosTotales()).isEqualTo(usuariosAntes);
        assertThat(kyc.tieneDocumentoDe(repetida.usuarioId()))
                .as("kyc no recibe nada del señuelo")
                .isFalse();
        assertThat(avisosDe(duenio.usuarioId())).isEqualTo(avisosAntes + 1);
    }

    @Test
    @DisplayName(
            "Dado un dueño al que ya se le avisó el tope del día · Cuando se insiste con su teléfono · Entonces no recibe más avisos y la respuesta es la misma")
    void elAvisoTieneTopePorDia() {
        var duenio = registrar("+59177000037", "3737371");
        long antes = avisosDe(duenio.usuarioId());
        for (int i = 0; i < 7; i++) {
            SalidaRegistro r = registrar("+59177000037", "37373" + (80 + i));
            assertThat(r.usuarioId()).isNotNull();
        }
        // El tope por defecto es 3 por dia (aportaya.identidad.aviso-alta-ajena.tope-por-dia).
        assertThat(avisosDe(duenio.usuarioId()) - antes).isEqualTo(3);
    }

    @Test
    @DisplayName(
            "Dado un telefono ya registrado · Cuando la clave es corta o falta el contrato o la licencia · Entonces fallan igual que con un dato libre, para que el error no delate la cuenta")
    void lasValidacionesCorrenIgualConUnDatoRegistrado() {
        registrar("+59177000038", "3838381");

        assertThatThrownBy(() -> registrarConClave("+59177000038", "3838382", "corta".toCharArray()))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU01-06"));
        assertThatThrownBy(() -> registrarSinContrato("+59177000038", "3838383"))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU01-04"));
        assertThatThrownBy(() -> registrarSinLicencia("+59177000038", "3838384"))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU01-05"));
        assertThatThrownBy(() -> registrarConClave("+59177000039", "3838381", "corta".toCharArray()))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU01-06"));
    }

    @Test
    @DisplayName(
            "Dado que kyc no responde · Cuando llega un documento libre o ya registrado · Entonces AP-CU01-13 en los dos casos y no se adivina el dato")
    void kycCaidoFallaIgualConDocumentoLibreYRegistrado() {
        registrar("+59177000040", "4040401");
        kyc.caerse();
        try {
            for (String documento : new String[] {"4040401", "4040402"}) {
                assertThatThrownBy(() -> registrar("+59177000041", documento))
                        .isInstanceOfSatisfying(
                                ErrorDeNegocio.class,
                                e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU01-13"));
            }
        } finally {
            kyc.reponer();
        }
    }

    /**
     * El margen de tiempo (DoD de F1.L4.M13): con el piso configurado, el alta de un dato registrado y la de uno libre
     * tardan lo mismo dentro de un margen declarado de 250 ms. Medicion pegada en la evidencia.
     */
    @Test
    @DisplayName(
            "Dado un dato ya registrado y uno libre · Cuando se mide el tiempo de la respuesta del alta · Entonces tardan lo mismo, dentro de 250 ms")
    void elTiempoDeLaRespuestaEsElMismo() {
        var conPiso = new CU01RegistrarUsuario(
                new AperturaDelAlta(
                        new Datos(dsl),
                        new RegistroRepositorio(),
                        new Outbox("identidad"),
                        Reloj.delSistema(),
                        Ids.seguros(),
                        new Argon2Hasheador("pimienta-de-prueba"),
                        new bo.aportaya.identidad.aplicacion.ContactoConfirmadoDelAlta(org.mockito.Mockito.mock(
                                bo.aportaya.identidad.infraestructura.VerificacionCorreoRepositorio.class)),
                        8,
                        5,
                        Integer.MAX_VALUE,
                        3),
                kyc,
                Reloj.delSistema(),
                600L,
                18);
        registrar("+59177000042", "4242421");
        long[] libres = new long[5];
        long[] repetidos = new long[5];
        for (int i = 0; i < 5; i++) {
            final int n = i;
            libres[i] = medirMs(() -> transaccion.execute(e ->
                    conPiso.ejecutar(entrada("+5917700" + (5000 + n), "50" + (5000 + n), true, true), contexto())));
            repetidos[i] = medirMs(() -> transaccion.execute(
                    e -> conPiso.ejecutar(entrada("+59177000042", "60" + (6000 + n), true, true), contexto())));
        }
        double mediaLibre = media(libres);
        double mediaRepetido = media(repetidos);
        System.out.println("MEDICION F1.L4.M13 alta · libre ms=" + java.util.Arrays.toString(libres)
                + " media=" + mediaLibre + " · registrado ms=" + java.util.Arrays.toString(repetidos)
                + " media=" + mediaRepetido + " · diferencia=" + Math.abs(mediaLibre - mediaRepetido));
        assertThat(Math.abs(mediaLibre - mediaRepetido)).isLessThan(250.0);
        assertThat(mediaRepetido).isGreaterThanOrEqualTo(600.0);
    }

    private static long medirMs(Runnable accion) {
        long inicio = System.nanoTime();
        accion.run();
        return (System.nanoTime() - inicio) / 1_000_000L;
    }

    private static double media(long[] v) {
        return java.util.Arrays.stream(v).average().orElse(0);
    }

    private boolean existeUsuario(UUID id) {
        return siembra.fetchExists(
                org.jooq.impl.DSL.table("identidad.usuario"),
                org.jooq.impl.DSL.field("id").eq(id));
    }

    private long avisosDe(UUID usuarioId) {
        return ((Number) siembra.fetchOne(
                                "SELECT count(*) FROM identidad.evento_dominio WHERE agregado_id = ? AND tipo = ?",
                                usuarioId,
                                TIPO_AVISO)
                        .get(0))
                .longValue();
    }

    private String cargaDelUltimoAviso(UUID usuarioId) {
        return String.valueOf(siembra.fetchOne(
                        "SELECT payload::text FROM identidad.evento_dominio WHERE agregado_id = ? AND tipo = ? ORDER BY ocurrido_en DESC LIMIT 1",
                        usuarioId,
                        TIPO_AVISO)
                .get(0));
    }

    private static EntradaRegistro conCorreo(EntradaRegistro e, String correo) {
        return new EntradaRegistro(
                e.telefonoE164(),
                e.nombres(),
                e.apellidos(),
                e.fechaNacimiento(),
                correo,
                e.canalVerificacion(),
                e.verificacionCorreoId(),
                e.documento(),
                e.numeroCifrado(),
                e.contrasena(),
                e.aceptaContratos(),
                e.licenciaHabilitaBilletera(),
                e.ip(),
                e.agente());
    }
}
