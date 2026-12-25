package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.socios.dominio.BeneficiarioFinal;
import bo.aportaya.publicidad.socios.dominio.BeneficiarioFinal.Criterio;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.DatosDelNegocio;
import bo.aportaya.publicidad.socios.infraestructura.ConsumidorDeCribadosKafka;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * E7 · CU-143: corregir los datos, declarar beneficiarios finales, avisar que esta listo y que quien cargo no aprueba,
 * contra PostgreSQL real. R-PUB-30 y R-PUB-34. Datos SINTETICOS.
 */
class CU143CargarExpedienteTest extends BaseDeSocios {

    static void rechaza(int estado, String codigo, org.assertj.core.api.ThrowableAssert.ThrowingCallable accion) {
        CU145PermisosDelUsuarioTest.rechaza(estado, codigo, accion);
    }

    static DatosDelNegocio datos(String razonSocial, String nit) {
        return new DatosDelNegocio(
                razonSocial,
                nit,
                "SEPREC-" + SECUENCIA.incrementAndGet(),
                "Calle nueva 5",
                "Hogar",
                "n@ejemplo.bo",
                null);
    }

    static BeneficiarioFinal persona(String documento, Criterio criterio, String porcentaje) {
        return new BeneficiarioFinal(
                UUID.randomUUID(),
                "Persona " + documento,
                documento,
                criterio,
                porcentaje == null ? null : new BigDecimal(porcentaje),
                false,
                null);
    }

    void declarar(UUID socio, UUID quien, BeneficiarioFinal... personas) {
        cargar.declararBeneficiarios(socio, List.of(personas), version(socio), sesionDe(quien));
    }

    @Test
    @DisplayName(
            "Dado un expediente que otra persona cambió después de abrirlo · Cuando guardo mis cambios sobre la versión vieja · Entonces recibo 409 AP-CU143-13 y lo de la otra persona no se pisa")
    void editarConVersion() {
        UUID operador = usuario();
        UUID socio = socioNuevo();
        var v = cargar.editar(socio, datos("Comercio corregido", "7700001"), 0, sesionDe(operador));
        assertThat(v.ficha().razonSocial()).isEqualTo("Comercio corregido");
        assertThat(v.ficha().version()).isEqualTo(1);
        rechaza(409, "AP-CU143-13", () -> cargar.editar(socio, datos("Pisa", "7700002"), 0, sesionDe(usuario())));
        assertThat(uno("SELECT razon_social FROM publicidad.socio_comercial WHERE id = ?", socio))
                .isEqualTo("Comercio corregido");
        UUID otro = socioNuevo();
        rechaza(409, "AP-CU143-01", () -> cargar.editar(otro, datos("Repetido", "7700001"), 0, sesionDe(operador)));
        UUID aprobado = socioActivoConProducto();
        rechaza(
                409,
                "AP-CU143-07",
                () -> cargar.editar(aprobado, datos("Tarde", "7700003"), version(aprobado), sesionDe(operador)));
    }

    @Test
    @DisplayName(
            "Dado un expediente completo y cribado · Cuando el operador corrige la razón social o el NIT · Entonces hay que cribar de nuevo a la empresa y a sus beneficiarios; corregir el domicilio no lo pide")
    void editarInvalidaElCribado() {
        UUID operador = usuario();
        UUID socio = expedienteCompleto(operador);
        var f = expedientes.ver(socio, sesionDe(operador)).ficha();
        var v = cargar.editar(
                socio,
                new DatosDelNegocio(
                        f.razonSocial(), f.nit(), f.matriculaSeprec(), "Otra calle 9", null, "x@ejemplo.bo", null),
                f.version(),
                sesionDe(operador));
        assertThat(v.faltantes()).isEmpty();
        v = cargar.editar(
                socio,
                new DatosDelNegocio(
                        "Otra empresa", f.nit(), f.matriculaSeprec(), "Otra calle 9", null, "x@ejemplo.bo", null),
                v.ficha().version(),
                sesionDe(operador));
        assertThat(v.faltantes()).containsExactlyInAnyOrder("CRIBADO", "CRIBADO_BENEFICIARIOS");
    }

    @Test
    @DisplayName(
            "Dado un operador que subió un documento de un expediente que abrió otra persona · Cuando intenta aprobarlo · Entonces recibe 403 AP-CU143-06, y un UPDATE directo lo rechaza la base (R-PUB-30)")
    void quienCargaNoAprueba() {
        UUID abre = usuario();
        UUID ayuda = usuario();
        UUID socio = expedienteCompleto(abre);
        documentos.subir(socio, "NIT", pdf(), UUID.randomUUID().toString(), sesionDe(ayuda));
        assertThat(expedientes.ver(socio, sesionDe(ayuda)).abiertoPorMi()).isFalse();
        assertThat(expedientes.ver(socio, sesionDe(ayuda)).cargadoPorMi()).isTrue();
        rechaza(403, "AP-CU143-06", () -> resolver(socio, "APROBAR", null, sesionDe(ayuda)));
        assertThatThrownBy(() -> fixtura.execute(
                        """
                        UPDATE publicidad.expediente_kyb_socio SET estado = 'APROBADO', resuelto_por = ?, resuelto_en = now()
                         WHERE socio_comercial_id = ?
                        """,
                        ayuda,
                        socio))
                .hasMessageContaining("R-PUB-30");
        assertThat(resolver(socio, "APROBAR", null, sesionDe(usuario())).pasoActual())
                .isEqualTo("PAQUETE");
    }

    @Test
    @DisplayName("rechaza decidir sobre una versión que ya cambió (409 AP-CU143-13)")
    void decidirConVersion() {
        UUID abre = usuario();
        UUID socio = expedienteCompleto(abre);
        int mirada = version(socio);
        declarar(socio, abre, persona("2000001", Criterio.PARTICIPACION, "80"));
        rechaza(409, "AP-CU143-13", () -> cu143.resolver(socio, "APROBAR", null, mirada, sesionDe(usuario())));
    }

    @Test
    @DisplayName(
            "rechaza aprobar si mientras tanto se reemplazó un documento: se decide sobre el papel que se miró (409)")
    void documentoReemplazado() {
        UUID abre = usuario();
        UUID socio = expedienteCompleto(abre);
        int mirada = version(socio);
        String clave = UUID.randomUUID().toString();
        documentos.subir(socio, "PODER_REPRESENTANTE", pdf(), clave, sesionDe(abre));
        rechaza(409, "AP-CU143-13", () -> cu143.resolver(socio, "APROBAR", null, mirada, sesionDe(usuario())));
        int conElNuevo = version(socio);
        documentos.subir(socio, "PODER_REPRESENTANTE", pdf(), clave, sesionDe(abre)); // el mismo envio, repetido
        assertThat(version(socio)).isEqualTo(conElNuevo);
        assertThat(cu143.resolver(socio, "APROBAR", null, conElNuevo, sesionDe(usuario()))
                        .ficha()
                        .estado())
                .isEqualTo("APROBADO");
    }

    @Test
    @DisplayName("rechaza designar a otro representante sobre una versión que ya cambió (409 AP-CU143-13)")
    void dosDesignaciones() {
        UUID opera = usuario();
        UUID socio = socioNuevo();
        UUID una = usuario();
        UUID otra = usuario();
        identidad.niveles.put(una, "INTERMEDIO");
        identidad.niveles.put(otra, "INTERMEDIO");
        int mirada = version(socio);
        cargar.designarRepresentante(socio, una, null, mirada, sesionDe(opera));
        rechaza(409, "AP-CU143-13", () -> cargar.designarRepresentante(socio, otra, null, mirada, sesionDe(usuario())));
    }

    @Test
    @DisplayName("rechaza una declaración que no respeta la cascada del D.S. 4904 art. 17 (422 AP-CU143-14, R-PUB-34)")
    void cascada() {
        UUID quien = usuario();
        UUID socio = socioNuevo();
        rechaza(422, "AP-CU143-14", () -> declarar(socio, quien, persona("1", Criterio.PARTICIPACION, "19.99")));
        rechaza(422, "AP-CU143-14", () -> declarar(socio, quien, persona("1", Criterio.PARTICIPACION, null)));
        rechaza(
                422,
                "AP-CU143-14",
                () -> declarar(
                        socio,
                        quien,
                        persona("1", Criterio.PARTICIPACION, "60"),
                        persona("2", Criterio.PARTICIPACION, "50")));
        rechaza(
                422,
                "AP-CU143-14",
                () -> declarar(
                        socio,
                        quien,
                        persona("1", Criterio.PARTICIPACION, "60"),
                        persona("2", Criterio.ALTA_GERENCIA, null)));
        rechaza(
                422,
                "AP-CU143-14",
                () -> declarar(
                        socio,
                        quien,
                        persona("1", Criterio.PARTICIPACION, "30"),
                        persona("1", Criterio.CONTROL, null)));
        declarar(socio, quien, persona("1", Criterio.PARTICIPACION, "20"), persona("2", Criterio.CONTROL, null));
        declarar(socio, quien, persona("3", Criterio.ALTA_GERENCIA, null));
        assertThat(expedientes.ver(socio, sesionDe(quien)).beneficiarios())
                .singleElement()
                .satisfies(b -> assertThat(b.documento()).isEqualTo("3"));
        assertThat(contar(
                        "SELECT count(*) FROM publicidad.beneficiario_final_socio WHERE socio_comercial_id = ?", socio))
                .as("la declaración anterior se conserva como sustituida")
                .isEqualTo(3);
    }

    @Test
    @DisplayName("rechaza aprobar con un beneficiario en coincidencia hasta que cumplimiento la descarta")
    void cribadoDeBeneficiarios() {
        UUID abre = usuario();
        UUID socio = expedienteCompleto(abre);
        cumplimiento.porDocumento.put("3000009", "COINCIDENCIA_POTENCIAL");
        declarar(
                socio,
                abre,
                beneficiario("Persona Duena", "1000001", "60"),
                persona("3000009", Criterio.PARTICIPACION, "40"));
        var v = cribar(socio, UUID.randomUUID().toString(), sesionDe(abre));
        assertThat(v.faltantes()).containsExactly("CRIBADO_BENEFICIARIOS");
        rechaza(409, "AP-CU143-05", () -> resolver(socio, "APROBAR", null, sesionDe(usuario())));
        UUID cribado = UUID.fromString(uno(
                "SELECT cribado_id FROM publicidad.beneficiario_final_socio WHERE documento = '3000009' AND socio_comercial_id = ? AND sustituido_en IS NULL",
                socio));
        var consumidor =
                new ConsumidorDeCribadosKafka(datos, expedientesRepo, cargaRepo, transacciones, Reloj.delSistema());
        String cuerpo =
                "{\"cribadoId\":\"" + cribado + "\",\"referenciaId\":\"" + socio + "\",\"resultado\":\"DESCARTADA\"}";
        UUID evento = UUID.randomUUID();
        assertThat(consumidor.procesar(evento, UUID.randomUUID(), cuerpo)).isTrue();
        assertThat(consumidor.procesar(evento, UUID.randomUUID(), cuerpo)).isFalse();
        assertThat(resolver(socio, "APROBAR", null, sesionDe(usuario())).ficha().estado())
                .isEqualTo("APROBADO");
    }

    @Test
    @DisplayName("reintento de la declaración: quien sigue igual conserva su cribado y el que cambió vuelve a cribarse")
    void reDeclararConservaElCribado() {
        UUID abre = usuario();
        UUID socio = expedienteCompleto(abre);
        declarar(socio, abre, beneficiario("Persona Duena", "1000001", "100"));
        assertThat(expedientes.ver(socio, sesionDe(abre)).faltantes()).isEmpty();
        declarar(socio, abre, beneficiario("Persona Duena", "1000001", "90"));
        assertThat(expedientes.ver(socio, sesionDe(abre)).faltantes()).containsExactly("CRIBADO_BENEFICIARIOS");
    }

    @Test
    @DisplayName(
            "rechaza enviar a revisión un expediente incompleto (409 con lo que falta); corregido, levanta la observación")
    void enviarARevision() {
        UUID abre = usuario();
        UUID vacio = socioNuevo();
        assertThatThrownBy(() -> cargar.enviarARevision(vacio, 0, sesionDe(abre)))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.detalle().get("faltantes"))
                                .asInstanceOf(org.assertj.core.api.InstanceOfAssertFactories.LIST)
                                .contains("DOCUMENTO_NIT", "REPRESENTANTE_LEGAL", "BENEFICIARIOS_FINALES")
                                .doesNotContain("CUENTA_BANCARIA_VERIFICADA", "CRIBADO"));
        UUID socio = expedienteCompleto(abre);
        resolver(socio, "OBSERVAR", "Falta aclarar el domicilio", sesionDe(usuario()));
        var v = cargar.enviarARevision(socio, version(socio), sesionDe(abre));
        assertThat(v.ficha().estado()).isEqualTo("EN_REVISION");
        assertThat(v.ficha().motivoDecision()).isNull();
        assertThat(v.pasoActual()).isEqualTo("DECISION");
    }

    @Test
    @DisplayName(
            "Dado un representante con cuenta · Cuando el operador lo designa por su correo · Entonces queda designado con su KYC, y si nadie tiene ese correo recibe 404")
    void representantePorCorreo() {
        UUID operador = usuario();
        UUID socio = socioNuevo();
        UUID persona = usuario();
        identidad.niveles.put(persona, "INTERMEDIO");
        accesos.porCorreo.put("rep@ejemplo.bo", persona);
        rechaza(
                404,
                "AP-VAL-05",
                () -> cargar.designarRepresentante(
                        socio, null, "nadie@ejemplo.bo", version(socio), sesionDe(operador)));
        rechaza(
                400,
                "AP-VAL-01",
                () -> cargar.designarRepresentante(socio, null, " ", version(socio), sesionDe(operador)));
        rechaza(
                400,
                "AP-VAL-01",
                () -> cargar.designarRepresentante(
                        socio, persona, "rep@ejemplo.bo", version(socio), sesionDe(operador)));
        var v = cargar.designarRepresentante(socio, null, "rep@ejemplo.bo", version(socio), sesionDe(operador));
        assertThat(v.ficha().representanteLegalId()).isEqualTo(persona);
        assertThat(v.nombreDelRepresentante()).contains("Prueba S.");
        cribar(socio, UUID.randomUUID().toString(), sesionDe(operador));
        assertThat(cumplimiento.pedidos.get(0).representante().nombre())
                .as("cumplimiento coteja nombres: sin él rechaza el cribado (C3)")
                .isEqualTo("Prueba Sintetica Socios");
    }
}
