import { describe, expect, it } from 'vitest'
import { GW, boton, configurar, elegir, esperar, texto } from '../publicidad.apoyo'
import { SeccionDeAccesos } from './seccion-de-accesos'
import { SOCIO, errorApi, expediente, montarCon } from './socios.apoyo'

const URL = `${GW}/socios/${SOCIO}/usuarios`
const sinRol = (p = {}) => ({ representanteId: 'r-9', nombre: 'Rosa M.', correoEnmascarado: 'r***@e***.invalid', desde: '2026-10-05T12:00:00Z', version: 4, ...p })
const montada = async (lista: object) => {
  const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
  const f = await montarCon(SeccionDeAccesos, { expediente: expediente({ estado: 'APROBADO', estadoSocio: 'ACTIVO', faltantes: [], paquete: { paqueteId: 'p-1', nombre: 'General' } }) })
  http.expectOne(URL).flush(lista)
  await esperar(f)
  return { http, f }
}

/** CU-145 · Quien quedó vinculada sin rol: se elige uno, no se adivina, y va con la versión leída (doble del gateway, regla 65). */
describe('PersonasSinRol · CU-145', () => {
  it('no trae un rol puesto; con uno elegido da el acceso en un paso y vuelve a pedir la lista', async () => {
    const { http, f } = await montada({ items: [], sinRol: [sinRol()] })
    expect(texto(f)).toContain('Este negocio no tiene a nadie que lo administre')
    boton(f.nativeElement, 'Dar acceso')!.click()
    await esperar(f)
    http.expectNone(`${URL}/r-9/rol`)
    expect(texto(f)).toContain('Elegí qué rol le corresponde.')
    await elegir(f, 'Rol de Rosa M.', 'ADMIN')
    boton(f.nativeElement, 'Dar acceso')!.click()
    boton(f.nativeElement, 'Dar acceso')!.click()
    await esperar(f)
    const p = http.expectOne(`${URL}/r-9/rol`)
    expect(p.request.body).toEqual({ rol: 'ADMIN', version: 4 })
    expect(p.request.headers.has('Idempotency-Key')).toBe(true)
    const usuario = { representanteId: 'r-9', usuarioId: 'u-9', nombre: 'Rosa M.', rol: 'ADMIN', estado: 'ACTIVO', creadoEn: '2026-10-05T12:00:00Z', version: 5, acceso: { estado: 'INVITACION_PENDIENTE' }, invitacionEnviada: true }
    p.flush(usuario)
    await esperar(f)
    http.expectOne(URL).flush({ items: [usuario], sinRol: [] })
    await esperar(f)
    expect(texto(f)).toContain('Le mandamos el enlace para activar su acceso')
    expect(texto(f)).not.toContain('Personas sin rol')
    expect(texto(f)).not.toContain('no tiene a nadie que lo administre')
  })

  it('si otra persona se lo dio antes, lo explica y trae la lista nueva', async () => {
    const { http, f } = await montada({ items: [], sinRol: [sinRol()] })
    await elegir(f, 'Rol de Rosa M.', 'VENTAS')
    boton(f.nativeElement, 'Dar acceso')!.click()
    await esperar(f)
    http.expectOne(`${URL}/r-9/rol`).flush(errorApi('AP-CU145-12'), { status: 409, statusText: 'x' })
    await esperar(f)
    http.expectOne(URL).flush({ items: [], sinRol: [sinRol({ version: 5 })] })
    await esperar(f)
    expect(texto(f)).toContain('Otra persona cambió a este usuario')
  })
})
