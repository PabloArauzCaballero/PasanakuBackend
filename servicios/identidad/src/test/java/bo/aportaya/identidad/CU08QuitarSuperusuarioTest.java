package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-08 contra PostgreSQL · quitar SUPER_ADMIN pide dos personas y nunca deja la plataforma sin ninguno (condicion 268). */
class CU08QuitarSuperusuarioTest extends BaseDeSuperusuarios {

    @Test
    @DisplayName(
            "Dado un superusuario · Cuando una persona pide quitarle el rol · Entonces no cambia nada hasta que otra lo aprueba")
    void dosPersonas() {
        enTransaccionQueSeDeshace(() -> {
            UUID saliente = superusuario();
            superusuario();
            fixtura.sesionAbierta(saliente);
            UUID quien = operador();

            var pedido = quitar(quien, saliente);
            assertThat(pedido.revocadaEn()).isNull();
            sigueSiendoSuperusuario(saliente);
            assertThat(sesionesVivas(saliente)).isEqualTo(1);
            // Pedir lo mismo devuelve el mismo pedido.
            UUID solicitud = pedido.solicitudId().orElseThrow();
            assertThat(quitar(operador(), saliente).solicitudId()).contains(solicitud);

            assertThat(solicitudes
                            .aprobar(solicitud, MOTIVO, EVIDENCIA, como(operador()))
                            .estado())
                    .isEqualTo("APLICADO");
            assertThat(asignaciones(saliente)).isZero();
            assertThat(sesionesVivas(saliente)).isZero();
        });
    }

    @Test
    @DisplayName(
            "Dado un pedido de quitar a un superusuario · Cuando lo resuelve quien lo pidió o la persona afectada · Entonces se rechaza")
    void niQuienPideNiElAfectado() {
        enTransaccionQueSeDeshace(() -> {
            UUID saliente = superusuario();
            superusuario();
            UUID quien = operador();
            UUID solicitud = quitar(quien, saliente).solicitudId().orElseThrow();

            rechaza("AP-CU135-12", () -> solicitudes.aprobar(solicitud, MOTIVO, EVIDENCIA, como(quien)));
            rechaza("AP-CU08-04", () -> solicitudes.aprobar(solicitud, MOTIVO, EVIDENCIA, como(saliente)));
            rechaza("AP-CU08-04", () -> solicitudes.rechazar(solicitud, MOTIVO, EVIDENCIA, como(saliente)));
            sigueSiendoSuperusuario(saliente);
        });
    }

    @Test
    @DisplayName(
            "Dado un solo superusuario que puede entrar · Cuando se pide quitarlo · Entonces se rechaza con ULTIMO_SUPERUSUARIO aunque haya otro invitado que nunca activó su segundo factor")
    void nuncaElUltimo() {
        enTransaccionQueSeDeshace(() -> {
            UUID unico = superusuario();
            UUID invitado = invitadoComoSuperusuario();
            rechaza("AP-CU08-21", () -> quitar(operador(), unico));

            // Al invitado si se le puede quitar: el que puede entrar sigue.
            assertThat(quitar(operador(), invitado).solicitudId()).isPresent();
        });
    }

    @Test
    @DisplayName(
            "Dado un pedido en espera · Cuando antes de aprobarlo se suspendió al otro superusuario · Entonces aprobar se rechaza con ULTIMO_SUPERUSUARIO")
    void seVuelveAMirarAlAprobar() {
        enTransaccionQueSeDeshace(() -> {
            UUID saliente = superusuario();
            UUID otro = superusuario();
            UUID solicitud = quitar(operador(), saliente).solicitudId().orElseThrow();
            semilla.execute("UPDATE identidad.usuario SET estado = 'SUSPENDIDO' WHERE id = ?", otro);

            rechaza("AP-CU08-21", () -> solicitudes.aprobar(solicitud, MOTIVO, EVIDENCIA, como(operador())));
            sigueSiendoSuperusuario(saliente);
        });
    }

    @Test
    @DisplayName(
            "Dado un superusuario · Cuando se lo quiere dar de baja directamente · Entonces se rechaza con SUPERUSUARIO_SIN_QUITAR")
    void laBajaNoEsUnAtajo() {
        enTransaccionQueSeDeshace(() -> {
            UUID saliente = superusuario();
            superusuario();
            rechaza("AP-CU08-22", () -> baja.ejecutar(saliente, MOTIVO_LARGO, EVIDENCIA, como(operador())));
            sigueSiendoSuperusuario(saliente);
            assertThat(estadoDe(saliente)).isEqualTo("ACTIVO");
        });
    }

    @Test
    @DisplayName(
            "Dado un pedido de quitar a un superusuario de hace ocho días · Cuando se pide de nuevo · Entonces el viejo vence y queda uno nuevo")
    void elPedidoViejoVence() {
        enTransaccionQueSeDeshace(() -> {
            UUID saliente = superusuario();
            superusuario();
            UUID viejo = quitar(operador(), saliente).solicitudId().orElseThrow();
            semilla.execute(
                    "UPDATE identidad.solicitud_cambio_rol SET propuesta_en = now() - interval '8 days' WHERE id = ?",
                    viejo);

            assertThat(quitar(operador(), saliente).solicitudId())
                    .isPresent()
                    .get()
                    .isNotEqualTo(viejo);
            assertThat(columna("SELECT estado FROM identidad.solicitud_cambio_rol WHERE id = ?", viejo))
                    .isEqualTo("VENCIDA");
        });
    }
}
