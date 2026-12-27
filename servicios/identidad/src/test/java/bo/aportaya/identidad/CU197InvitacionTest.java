package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.aplicacion.CU197InvitacionDeOperador;
import bo.aportaya.identidad.aplicacion.CU197InvitacionDeOperador.Situacion;
import bo.aportaya.identidad.aplicacion.EmisorDeInvitaciones;
import bo.aportaya.identidad.dominio.AlcanceDeCuenta;
import bo.aportaya.identidad.infraestructura.InvitacionesDeOperadorRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-197 · Saber si la invitacion salio, reenviarla con limites y que usarla deje el correo probado. */
class CU197InvitacionTest extends BaseDeAccesoDeOperador {

    @Test
    @DisplayName(
            "Dado un operador invitado · Cuando un administrador mira su ficha · Entonces ve la invitación como enviada solo si el proveedor aceptó el correo")
    void seVeSiSalio() {
        UUID enviado = recienDadoDeAlta("+59176197001");
        emitirComoServicio(enviado, AlcanceDeCuenta.ALTA);
        var estado = consultar(invitacion, enviado);
        assertThat(estado.situacion()).isEqualTo(Situacion.ENVIADA);
        assertThat(estado.ultima().orElseThrow().enviadaEn()).isNotNull();
        assertThat(estado.ultima().orElseThrow().destinoEnmascarado()).startsWith("o***@");

        UUID fallido = recienDadoDeAlta("+59176197002");
        CU197InvitacionDeOperador conProveedorCaido = conProveedorCaido();
        assertThat(consultar(conProveedorCaido, fallido).situacion()).isEqualTo(Situacion.SIN_INVITACION);
        reenviar(conProveedorCaido, fallido);
        assertThat(consultar(conProveedorCaido, fallido).situacion()).isEqualTo(Situacion.SIN_CONFIRMAR);
    }

    @Test
    @DisplayName(
            "Dado una invitación ya enviada · Cuando se reenvía · Entonces el enlace anterior deja de servir y el nuevo funciona · Y no se puede repetir antes de la espera ni pasar el tope del día")
    void reenvioConLimites() {
        UUID usuario = recienDadoDeAlta("+59176197003");
        emitirComoServicio(usuario, AlcanceDeCuenta.ALTA);
        String primero = correo.ultimoToken();

        assertThat(consultar(invitacion, usuario).puedeReenviar()).isFalse();
        assertThat(rechazoDe(() -> reenviar(invitacion, usuario))).isEqualTo("AP-CU08-18");
        assertThat(correo.enlaces).hasSize(1);

        for (int i = 2; i <= 5; i++) {
            pasanSeisMinutos(usuario);
            reenviar(invitacion, usuario);
            assertThat(correo.enlaces).hasSize(i);
        }
        assertThat(rechazoDeConsultar(primero)).startsWith("AP-CU09-04");
        assertThat(rechazoDeConsultar(correo.ultimoToken())).isEqualTo("SIN RECHAZO");
        assertThat(avisosDe(usuario, "INVITACION_REENVIADA")).isEqualTo(4);

        pasanSeisMinutos(usuario);
        assertThat(rechazoDe(() -> reenviar(invitacion, usuario))).isEqualTo("AP-CU08-18");
        assertThat(consultar(invitacion, usuario).desde()).isNotNull();
    }

    @Test
    @DisplayName(
            "Dado un operador que ya definió su clave o que está suspendido · Cuando se quiere reenviar su invitación · Entonces se rechaza y no sale ningún correo")
    void noReabreUnaCuentaEnUso() {
        UUID conClave = operadorSinAutenticador("+59176197004");
        assertThat(rechazoDe(() -> reenviar(invitacion, conClave))).isEqualTo("AP-CU08-17");
        UUID suspendido = recienDadoDeAlta("+59176197005");
        siembra.execute("UPDATE identidad.usuario SET estado = 'SUSPENDIDO' WHERE id = ?", suspendido);
        assertThat(rechazoDe(() -> reenviar(invitacion, suspendido))).isEqualTo("AP-CU08-10");
        assertThat(correo.enlaces).isEmpty();
        UUID participante = fixtura.usuario("+59176197006");
        assertThat(comoServicio(() -> invitacion.consultar(participante, comoOperador(UUID.randomUUID()))))
                .as("un participante no existe en esta ruta")
                .isEmpty();
    }

    @Test
    @DisplayName(
            "Dado un superadministrador invitado · Cuando acepta su invitación · Entonces su correo queda comprobado y entra con clave, correo y autenticador · Y si después le cambian el correo deja de valer")
    void elSuperadministradorInvitadoEntra() {
        UUID usuario = recienDadoDeAlta("+59176197007");
        siembra.execute(
                "INSERT INTO identidad.rol (id, codigo, nombre, ambito, es_sistema) VALUES (gen_random_uuid(), 'SUPER_ADMIN', 'Super', 'GLOBAL', true) ON CONFLICT (codigo) DO NOTHING");
        fixtura.asignarRol(
                usuario, (UUID) siembra.fetchValue("SELECT id FROM identidad.rol WHERE codigo = 'SUPER_ADMIN'"));
        emitirComoServicio(usuario, AlcanceDeCuenta.ALTA);
        String enlace = correo.ultimoToken();
        var inicio = comoServicio(() -> invitaciones.iniciarFactor(enlace, origen()));
        assertThat(completarComoServicio(enlace, CLAVE, inicio.factorId(), totp(inicio.semillaBase32()))
                        .codigosDeRespaldo())
                .hasSize(10);
        assertThat(consultar(invitacion, usuario).situacion()).isEqualTo(Situacion.ACEPTADA);

        assertThat(codigoDe(ingresar(usuario, CLAVE, null, null))).isEqualTo("AP-CU04-13");
        pasaElTiempo(usuario);
        assertThat(ingresar(usuario, CLAVE, codigos.ultimo().codigo(), totp(inicio.semillaBase32()))
                        .sesionId())
                .isPresent();

        siembra.execute("UPDATE identidad.usuario SET correo = 'otro.super@ejemplo.test' WHERE id = ?", usuario);
        assertThat(codigoDe(ingresar(usuario, CLAVE, null, null))).isEqualTo("AP-CU04-07");
    }

    private UUID recienDadoDeAlta(String telefono) {
        UUID usuario = operadorConClaveInutilizable(telefono);
        siembra.execute("DELETE FROM identidad.credencial_acceso WHERE usuario_id = ?", usuario);
        return usuario;
    }

    private CU197InvitacionDeOperador.Estado consultar(CU197InvitacionDeOperador servicio, UUID usuario) {
        return comoServicio(() -> servicio.consultar(usuario, comoOperador(UUID.randomUUID())))
                .orElseThrow();
    }

    private void reenviar(CU197InvitacionDeOperador servicio, UUID usuario) {
        comoServicio(() -> servicio.reenviar(
                usuario, "No le llegó el correo", comoOperador(UUID.randomUUID()), "127.0.0.1", "prueba"));
    }

    private void pasanSeisMinutos(UUID usuario) {
        siembra.execute(
                "UPDATE identidad.token_verificacion SET emitido_en = emitido_en - interval '6 minutes' WHERE usuario_id = ?",
                usuario);
    }

    private CU197InvitacionDeOperador conProveedorCaido() {
        Datos datos = new Datos(dsl);
        var emisorCaido = new EmisorDeInvitaciones(
                PiezasDeOperador.tokens(),
                (destino, enlace, alcance, vigencia) -> {
                    throw new IllegalStateException("proveedor caido");
                },
                PiezasDeOperador.bitacora(),
                new CupoLibre(),
                Reloj.delSistema(),
                PiezasDeOperador.envios(datos, transaccion.getTransactionManager()),
                false,
                "https://backoffice.ejemplo.test");
        return new CU197InvitacionDeOperador(
                datos, new InvitacionesDeOperadorRepositorio(), emisorCaido, Reloj.delSistema());
    }
}
