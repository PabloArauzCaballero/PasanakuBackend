package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.RenovarSesion;
import bo.aportaya.identidad.infraestructura.SecretoDeInvitacion;
import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Ids;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-194 · Activar el primer autenticador desde el ingreso, sin una sesion que todavia no puede existir. */
class CU194SesionDeEnrolamientoTest extends BaseDeAccesoDeOperador {

    @Test
    @DisplayName(
            "Dado un operador con clave y sin autenticador · Cuando ingresa con su clave y el código de su correo · Entonces recibe un permiso corto para enrolar · Y no se abre ninguna sesión")
    void recibeSoloUnPermiso() {
        UUID usuario = operadorSinAutenticador("+59176194001");

        var primero = ingresar(usuario, CLAVE, null, null);
        assertThat(codigoDe(primero)).isEqualTo("AP-CU04-14");
        assertThat(primero.enrolamiento()).isEmpty();
        assertThat(codigos.ultimo().destino()).isEqualTo(correoDe(usuario));

        var segundo = ingresar(usuario, CLAVE, codigos.ultimo().codigo(), null);
        assertThat(segundo.enrolamiento()).isPresent();
        assertThat(segundo.usuarioId()).isEmpty();
        assertThat(segundo.sesionId()).isEmpty();
        assertThat(sesionesVivasDe(usuario)).isZero();
        assertThatThrownBy(() -> fixtura.sesionAbierta(usuario))
                .as("la base tampoco la deja abrir")
                .hasMessageContaining("R-SEG-10");
        assertThat(contar(
                        "SELECT count(*) FROM identidad.token_verificacion WHERE usuario_id = ? AND hash_token = ?",
                        usuario,
                        segundo.enrolamiento().orElseThrow().token()))
                .as("en la base solo queda el hash")
                .isZero();
        assertThat(avisosDe(usuario, "ENROLAMIENTO_INICIADO")).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un permiso de enrolamiento · Cuando confirma el código de su aplicación · Entonces el autenticador queda activo y entra con él · Y el permiso no sirve una segunda vez")
    void enrolaUnaSolaVez() {
        UUID usuario = operadorSinAutenticador("+59176194002");
        ingresar(usuario, CLAVE, null, null);
        String permiso = ingresar(usuario, CLAVE, codigos.ultimo().codigo(), null)
                .enrolamiento()
                .orElseThrow()
                .token();
        var inicio = comoServicio(() -> invitaciones.iniciarFactor(permiso, origen()));

        var malo = completarComoServicio(permiso, null, inicio.factorId(), "000000");
        assertThat(malo.rechazo().codigo().valor()).isEqualTo("AP-CU04-04");
        assertThat(factorConfirmadoDe(usuario)).isZero();

        assertThat(completarComoServicio(permiso, null, inicio.factorId(), totp(inicio.semillaBase32()))
                        .exito())
                .isTrue();
        assertThat(completarComoServicio(permiso, null, inicio.factorId(), totp(inicio.semillaBase32()))
                        .rechazo()
                        .codigo()
                        .valor())
                .isEqualTo("AP-CU09-04");

        pasaElTiempo(usuario);
        assertThat(ingresar(usuario, CLAVE, null, totp(inicio.semillaBase32())).sesionId())
                .isPresent();
    }

    @Test
    @DisplayName(
            "Dado un operador que ya tuvo un autenticador confirmado · Cuando intenta activar otro desde el ingreso · Entonces no recibe permiso, aunque el anterior esté apagado")
    void noReemplazaUnAutenticador() {
        UUID usuario = operadorSinAutenticador("+59176194003");
        ingresar(usuario, CLAVE, null, null);
        String permiso = ingresar(usuario, CLAVE, codigos.ultimo().codigo(), null)
                .enrolamiento()
                .orElseThrow()
                .token();
        // Aparece un TOTP por otro camino mientras el permiso sigue vivo.
        fixtura.factor(usuario, "TOTP", true, true);
        assertThat(rechazoDe(() -> comoServicio(() -> invitaciones.iniciarFactor(permiso, origen()))))
                .isEqualTo("AP-CU09-04");

        siembra.execute("UPDATE identidad.factor_mfa SET activo = false WHERE usuario_id = ?", usuario);
        int enviados = codigos.enviados.size();
        assertThat(codigoDe(ingresar(usuario, CLAVE, null, null))).isEqualTo("AP-CU04-06");
        assertThat(codigos.enviados).hasSize(enviados);
    }

    @Test
    @DisplayName(
            "Dado alguien que solo sabe la clave · Cuando prueba códigos del correo al azar · Entonces cada uno se rechaza y la cuenta se bloquea al quinto")
    void laClaveSolaNoAlcanza() {
        UUID usuario = operadorSinAutenticador("+59176194004");
        for (int i = 0; i < 5; i++) {
            ingresar(usuario, CLAVE, null, null);
            String malo = "111111".equals(codigos.ultimo().codigo()) ? "222222" : "111111";
            assertThat(codigoDe(ingresar(usuario, CLAVE, malo, null))).isEqualTo("AP-CU04-04");
        }
        assertThat(codigoDe(ingresar(usuario, CLAVE, null, null))).isEqualTo("AP-CU04-02");
        assertThat(factorConfirmadoDe(usuario)).isZero();
    }

    @Test
    @DisplayName(
            "Dado un operador sin autenticador · Cuando la clave es incorrecta o el correo no sale · Entonces no recibe permiso · Y la falla del correo no cuenta para el bloqueo")
    void claveMalaYCorreoCaido() {
        UUID usuario = operadorSinAutenticador("+59176194005");
        assertThat(codigoDe(ingresar(usuario, "clave-que-no-es", null, null))).isEqualTo("AP-CU04-01");
        assertThat(codigos.enviados).isEmpty();

        codigos.fallar(new IllegalStateException("proveedor caido"));
        for (int i = 0; i < 6; i++) {
            assertThat(codigoDe(ingresar(usuario, CLAVE, null, null))).isEqualTo("AP-CU04-15");
        }
    }

    @Test
    @DisplayName(
            "Dado un operador que gastó mal el código de su correo · Cuando pide otro antes del minuto · Entonces se le dice desde cuándo puede pedirlo")
    void antesDelMinutoDiceDesdeCuando() {
        UUID usuario = operadorSinAutenticador("+59176194029");
        var antes = Instant.now();
        ingresar(usuario, CLAVE, null, null);
        ingresar(usuario, CLAVE, "no-es", null);

        var espera = ingresar(usuario, CLAVE, null, null);

        assertThat(codigoDe(espera)).isEqualTo("AP-CU04-15");
        assertThat(espera.mensaje())
                .startsWith("Por ahora no podemos mandarte otro codigo. Volve a pedirlo a partir del ");
        assertThat(espera.desde().orElseThrow())
                .isBetween(
                        antes.plusSeconds(60).truncatedTo(ChronoUnit.MILLIS),
                        Instant.now().plusSeconds(60));
        assertThat(codigos.enviados).hasSize(1);

        assertThat(ingresar(usuario, "clave-que-no-es", null, null).desde()).isEmpty();
    }

    @Test
    @DisplayName(
            "Dado un permiso de enrolamiento · Cuando vence o se presenta para renovar una sesión · Entonces se rechaza")
    void venceYNoRenuevaSesion() {
        UUID usuario = operadorSinAutenticador("+59176194006");
        ingresar(usuario, CLAVE, null, null);
        String permiso = ingresar(usuario, CLAVE, codigos.ultimo().codigo(), null)
                .enrolamiento()
                .orElseThrow()
                .token();
        var renovar = new RenovarSesion(
                new Datos(dsl),
                new UsuarioRepositorio(),
                Reloj.delSistema(),
                Ids.seguros(),
                new SecretoDeInvitacion(PiezasDeOperador.PEPPER));
        assertThat(comoServicio(() -> renovar.renovar(
                                permiso,
                                "127.0.0.1",
                                "prueba",
                                UUID.randomUUID().toString()))
                        .renovada())
                .isFalse();

        siembra.execute(
                "UPDATE identidad.token_verificacion SET expira_en = now() - interval '1 second' WHERE usuario_id = ? AND proposito = 'ENROLAMIENTO_FACTOR'",
                usuario);
        assertThat(rechazoDe(() -> comoServicio(() -> invitaciones.iniciarFactor(permiso, origen()))))
                .isEqualTo("AP-CU09-04");
    }

    @Test
    @DisplayName(
            "Dado un operador sin autenticador que recuperó su clave hace menos de 72 horas · Cuando ingresa · Entonces no recibe código ni permiso y no cuenta para el bloqueo · Y pasado el plazo sí")
    void conLaClaveRecienRecuperadaEspera() {
        UUID usuario = operadorSinAutenticador("+59176194008");
        UUID aprobador = operadorConClaveInutilizable("+59176194009");
        siembra.execute(
                """
                INSERT INTO identidad.solicitud_recuperacion_acceso (id, usuario_id, alcance, estado, motivo, solicitada_en,
                  decidida_por, decidida_en, motivo_decision, enfriamiento_hasta, completada_en, clave_idempotencia)
                VALUES (gen_random_uuid(), ?, 'CLAVE', 'COMPLETADA', 'La olvidé', now() - interval '5 days', ?,
                  now() - interval '4 days', 'Verificado', now() - interval '3 days', now() - interval '71 hours', 'prueba-' || gen_random_uuid())
                """,
                usuario,
                aprobador);
        for (int i = 0; i < 6; i++) {
            assertThat(codigoDe(ingresar(usuario, CLAVE, null, null))).isEqualTo("AP-CU09-13");
        }
        assertThat(codigos.enviados).isEmpty();

        siembra.execute(
                "UPDATE identidad.solicitud_recuperacion_acceso SET completada_en = now() - interval '73 hours' WHERE usuario_id = ?",
                usuario);
        assertThat(codigoDe(ingresar(usuario, CLAVE, null, null))).isEqualTo("AP-CU04-14");
    }

    @Test
    @DisplayName(
            "Dado una cuenta de socio sin autenticador · Cuando ingresa · Entonces no recibe el permiso del personal interno")
    void elSocioNoEntraPorAca() {
        UUID usuario = operadorSinAutenticador("+59176194007");
        siembra.execute("DELETE FROM identidad.asignacion_rol WHERE usuario_id = ?", usuario);
        siembra.execute(
                "INSERT INTO identidad.rol (id, codigo, nombre, ambito, es_sistema) VALUES (gen_random_uuid(), 'ANUNCIANTE', 'Anunciante', 'GLOBAL', true) ON CONFLICT (codigo) DO NOTHING");
        fixtura.asignarRol(
                usuario, (UUID) siembra.fetchValue("SELECT id FROM identidad.rol WHERE codigo = 'ANUNCIANTE'"));
        assertThat(codigoDe(ingresar(usuario, CLAVE, null, null))).isEqualTo("AP-CU04-06");
        assertThat(codigos.enviados).isEmpty();
    }
}
