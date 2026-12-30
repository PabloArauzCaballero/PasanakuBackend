package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.publicidad.socios.dominio.CuentaDelNegocio.Cuenta;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H2.S1.M5 · resolver el expediente contra PostgreSQL real: cuatro ojos (403 AP-CU143-06), faltantes (409 AP-CU143-05
 * con la lista), aprobacion → socio ACTIVO en la misma transaccion con su evento en el outbox, y R-PUB-12 exigido por la
 * base aunque se salte el caso de uso. Nucleo (la cuenta) es el doble declarado de {@link DoblesDeSocios}.
 */
class CU143ResolverExpedienteTest extends BaseDeSocios {

    @Test
    @DisplayName(
            "Dado un expediente con documentos, representante con KYC, cribado SIN_COINCIDENCIA y cuenta verificada · "
                    + "Cuando un operador distinto del que lo abrió lo aprueba · Entonces el expediente queda APROBADO y el socio ACTIVO")
    void aprobar() {
        UUID abre = usuario();
        UUID aprueba = usuario();
        UUID socio = expedienteCompleto(abre);
        var vista = resolver(socio, "APROBAR", null, sesionDe(aprueba));
        assertThat(vista.ficha().estado()).isEqualTo("APROBADO");
        assertThat(vista.ficha().estadoSocio()).isEqualTo("ACTIVO");
        assertThat(vista.faltantes()).isEmpty();
        assertThat(contar("SELECT count(*) FROM publicidad.anunciante WHERE socio_comercial_id = ?", socio))
                .isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*) FROM publicidad.evento_dominio WHERE agregado_id = ?
                        AND tipo = 'publicidad.socio_comercial_activado'
                        """,
                        socio))
                .isEqualTo(1);
        // La misma decision repetida es idempotente: no duplica el evento ni el anunciante.
        resolver(socio, "APROBAR", null, sesionDe(aprueba));
        assertThat(contar("SELECT count(*) FROM publicidad.evento_dominio WHERE agregado_id = ?", socio))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza aprobar un expediente viejo cuyo representante no alcanza el nivel que hoy se exige "
            + "(409 con KYC_REPRESENTANTE; identidad caída: 503)")
    void nivelAlAprobar() {
        UUID socio = expedienteCompleto(usuario());
        UUID representante = UUID.fromString(
                uno("SELECT representante_legal_id::text FROM publicidad.socio_comercial WHERE id = ?", socio));
        identidad.niveles.put(representante, "BASICO");
        assertThatThrownBy(() -> resolver(socio, "APROBAR", null, sesionDe(usuario())))
                .isInstanceOfSatisfying(ErrorDeSocio.class, x -> {
                    assertThat(x.codigo()).isEqualTo("AP-CU143-05");
                    assertThat(x.detalle().get("faltantes")).isEqualTo(List.of("KYC_REPRESENTANTE"));
                });
        accesos.caida = true;
        assertThatThrownBy(() -> resolver(socio, "APROBAR", null, sesionDe(usuario())))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.codigo()).isEqualTo("AP-CU143-08"));
        assertThat(uno("SELECT estado FROM publicidad.socio_comercial WHERE id = ?", socio))
                .isEqualTo("POSTULADO");
    }

    @Test
    @DisplayName("Dado un expediente cuyo cribado dio COINCIDENCIA_POTENCIAL · Cuando el operador intenta aprobarlo · "
            + "Entonces recibe 409 AP-CU143-05 y el socio sigue POSTULADO")
    void conCoincidencia() {
        cumplimiento.resultado = "COINCIDENCIA_POTENCIAL";
        UUID abre = usuario();
        UUID socio = expedienteCompleto(abre);
        assertThatThrownBy(() -> resolver(socio, "APROBAR", null, sesionDe(usuario())))
                .isInstanceOfSatisfying(ErrorDeSocio.class, x -> {
                    assertThat(x.estado()).isEqualTo(409);
                    assertThat(x.codigo()).isEqualTo("AP-CU143-05");
                    assertThat(x.detalle().get("faltantes")).isEqualTo(List.of("CRIBADO"));
                });
        assertThat(uno("SELECT estado FROM publicidad.socio_comercial WHERE id = ?", socio))
                .isEqualTo("POSTULADO");
    }

    @Test
    @DisplayName("Dado un expediente abierto por un operador · Cuando ese mismo operador intenta aprobarlo · "
            + "Entonces recibe 403 AP-CU143-06 y nada cambia")
    void cuatroOjos() {
        UUID abre = usuario();
        UUID socio = expedienteCompleto(abre);
        assertThatThrownBy(() -> resolver(socio, "APROBAR", null, sesionDe(abre)))
                .isInstanceOfSatisfying(ErrorDeSocio.class, x -> {
                    assertThat(x.estado()).isEqualTo(403);
                    assertThat(x.codigo()).isEqualTo("AP-CU143-06");
                });
        assertThat(uno("SELECT estado FROM publicidad.expediente_kyb_socio WHERE socio_comercial_id = ?", socio))
                .isEqualTo("EN_REVISION");
    }

    @Test
    @DisplayName("rechaza aprobar sin cuenta verificada (409 con CUENTA_BANCARIA_VERIFICADA) y con núcleo caído (503)")
    void cuenta() {
        UUID socio = expedienteCompleto(usuario());
        nucleo.cuenta = Cuenta.leida("****4321", "PENDIENTE");
        assertThatThrownBy(() -> resolver(socio, "APROBAR", null, sesionDe(usuario())))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class,
                        x -> assertThat(x.detalle().get("faltantes")).isEqualTo(List.of("CUENTA_BANCARIA_VERIFICADA")));
        nucleo.cuenta = Cuenta.noDisponible();
        assertThatThrownBy(() -> resolver(socio, "APROBAR", null, sesionDe(usuario())))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.codigo()).isEqualTo("AP-CU143-08"));
        assertThat(uno("SELECT estado FROM publicidad.socio_comercial WHERE id = ?", socio))
                .isEqualTo("POSTULADO");
    }

    @Test
    @DisplayName("rechaza resolver un expediente ya resuelto (409 AP-CU143-07) y observar sin motivo (400)")
    void yaResueltoYMotivo() {
        UUID socio = expedienteCompleto(usuario());
        assertThatThrownBy(() -> resolver(socio, "OBSERVAR", " ", sesionDe(usuario())))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.estado()).isEqualTo(400));
        resolver(socio, "RECHAZAR", "Documentos ilegibles", sesionDe(usuario()));
        assertThatThrownBy(() -> resolver(socio, "APROBAR", null, sesionDe(usuario())))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.codigo()).isEqualTo("AP-CU143-07"));
        assertThat(uno("SELECT estado FROM publicidad.socio_comercial WHERE id = ?", socio))
                .isEqualTo("POSTULADO");
    }

    @Test
    @DisplayName(
            "rechaza en la base activar un socio con expediente sin aprobar o aprobar con el mismo operador (R-PUB-12)")
    void reglaEnLaBase() {
        UUID abre = usuario();
        UUID socio = expedienteCompleto(abre);
        assertThatThrownBy(() ->
                        fixtura.execute("UPDATE publicidad.socio_comercial SET estado = 'ACTIVO' WHERE id = ?", socio))
                .hasMessageContaining("R-PUB-12");
        assertThatThrownBy(() -> fixtura.execute(
                        """
                        UPDATE publicidad.expediente_kyb_socio
                           SET estado = 'APROBADO', resuelto_por = abierto_por, resuelto_en = now()
                         WHERE socio_comercial_id = ?
                        """,
                        socio))
                .hasMessageContaining("R-PUB-30");
        // El CHECK de R-PUB-12 sigue puesto debajo: el disparador de R-PUB-30, mas amplio, habla antes.
        assertThat(
                        contar(
                                "SELECT count(*) FROM pg_constraint WHERE conname = 'ck_expediente_kyb_socio_cuatro_ojos' AND convalidated"))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza que el representante legal apruebe su propio expediente (403 AP-CU143-06, el socio sigue POSTULADO, R0-641 #5)")
    void elRepresentanteNoSeAprueba() {
        UUID abre = usuario();
        UUID socio = expedienteCompleto(abre);
        UUID representante = UUID.fromString(
                uno("SELECT representante_legal_id::text FROM publicidad.socio_comercial WHERE id = ?", socio));
        assertThatThrownBy(() -> resolver(socio, "APROBAR", null, sesionDe(representante)))
                .isInstanceOfSatisfying(ErrorDeSocio.class, x -> {
                    assertThat(x.estado()).isEqualTo(403);
                    assertThat(x.codigo()).isEqualTo("AP-CU143-06");
                });
        assertThat(uno("SELECT estado FROM publicidad.socio_comercial WHERE id = ?", socio))
                .isEqualTo("POSTULADO");
    }

    @Test
    @DisplayName(
            "rechaza que un usuario con vínculo ACTIVO con el socio resuelva su expediente (403 AP-CU143-06 en la escritura, R0-641 #5)")
    void unUsuarioDelSocioNoResuelve() {
        UUID socio = expedienteCompleto(usuario());
        UUID delSocio = usuario();
        fixtura.execute(
                """
                INSERT INTO publicidad.representante_socio_comercial
                    (id, socio_comercial_id, usuario_id, estado, rol, registrado_por, creado_en)
                VALUES (?, ?, ?, 'ACTIVO', 'VENTAS', ?, now())
                """,
                UUID.randomUUID(),
                socio,
                delSocio,
                delSocio);
        assertThatThrownBy(() -> resolver(socio, "RECHAZAR", "Prueba", sesionDe(delSocio)))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.codigo()).isEqualTo("AP-CU143-06"));
        assertThat(uno("SELECT estado FROM publicidad.expediente_kyb_socio WHERE socio_comercial_id = ?", socio))
                .isEqualTo("EN_REVISION");
    }
}
