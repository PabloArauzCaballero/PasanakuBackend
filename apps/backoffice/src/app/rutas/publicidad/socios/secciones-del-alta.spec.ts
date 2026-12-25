import { describe, expect, it, vi } from 'vitest'
import { boton, configurar, elegir, esperar, GW, texto } from '../publicidad.apoyo'
import { PantallaDePaquetes } from './pantalla-de-paquetes'
import { SeccionDeAccesos } from './seccion-de-accesos'
import { SeccionDeBeneficiarios } from './seccion-de-beneficiarios'
import { SeccionDePaquete } from './seccion-de-paquete'
import { SeccionDeRepresentante } from './seccion-de-representante'
import { CATEGORIAS, SOCIO, errorApi, escribir, expediente, montarCon, paquete } from './socios.apoyo'

const EXP = `${GW}/socios/expedientes/${SOCIO}`
const aprobado = (p = {}) => expediente({ estado: 'APROBADO', estadoSocio: 'ACTIVO', faltantes: [], paquete: { paqueteId: 'p-1', nombre: 'General' }, ...p })
const usuario = (p = {}) => ({ representanteId: 'r-1', usuarioId: 'u-1', nombre: 'Ana P.', correoEnmascarado: 'a***@e***.invalid', rol: 'ADMIN', estado: 'ACTIVO', creadoEn: '2026-12-05T12:00:00Z', version: 0, acceso: { estado: 'INVITACION_VENCIDA' }, ...p })

describe('SeccionDeRepresentante · CU-143', () => {
  it('por correo: 404 dice qué tiene que hacer la persona; sin identidad verificada, junto al campo; después queda designada', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(SeccionDeRepresentante, { expediente: expediente({ representanteLegal: null }) })
    const cambio = vi.fn()
    f.componentInstance.cambio.subscribe(cambio)
    await escribir(f, 'Correo', 'rep@ejemplo.invalid')
    for (const [estado, codigo, dice] of [[404, 'AP-VAL-05', 'Nadie tiene cuenta con ese correo'], [409, 'AP-CU143-04', 'todavía no está verificada']] as const) {
      boton(f.nativeElement, 'Designar representante')!.click()
      await esperar(f)
      const p = http.expectOne(`${EXP}/representante-legal`)
      expect(p.request.body).toEqual({ version: 3, correo: 'rep@ejemplo.invalid' })
      p.flush(errorApi(codigo), { status: estado, statusText: 'x' })
      await esperar(f)
      expect(f.nativeElement.querySelector('ap-campo')!.textContent).toContain(dice)
    }
    boton(f.nativeElement, 'Designar representante')!.click()
    await esperar(f)
    http.expectOne(`${EXP}/representante-legal`).flush(expediente())
    await esperar(f)
    expect(cambio).toHaveBeenCalledOnce()
  })
})

describe('SeccionDeBeneficiarios · CU-143', () => {
  it('declara con la versión leída; el conflicto conserva lo escrito', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(SeccionDeBeneficiarios, { expediente: expediente({ beneficiarios: [] }) })
    boton(f.nativeElement, 'Declarar beneficiarios')!.click()
    await esperar(f)
    boton(f.nativeElement, 'Guardar declaración')!.click()
    await esperar(f)
    http.expectNone(`${EXP}/beneficiarios`)
    expect(texto(f)).toContain('Un número entre 20 y 100')
    await escribir(f, 'Nombre completo', 'Dueña Sintética')
    await escribir(f, 'Documento de identidad', '1000001')
    await escribir(f, 'Participación', '60,5')
    boton(f.nativeElement, 'Guardar declaración')!.click()
    await esperar(f)
    const p = http.expectOne(`${EXP}/beneficiarios`)
    expect(p.request.method).toBe('PUT')
    expect(p.request.body).toEqual({ version: 3, beneficiarios: [{ nombre: 'Dueña Sintética', documento: '1000001', criterio: 'PARTICIPACION', expuestoPoliticamente: false, porcentaje: '60.50' }] })
    p.flush(errorApi('AP-CU143-13'), { status: 409, statusText: 'x' })
    await esperar(f)
    expect(texto(f)).toContain('Otra persona cambió este expediente')
    expect((f.nativeElement.querySelector('ap-campo input') as HTMLInputElement).value).toBe('Dueña Sintética')
  })
  it('elegir «control» no pide porcentaje', async () => {
    configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(SeccionDeBeneficiarios, { expediente: expediente() })
    expect(texto(f)).toContain('***567')
    boton(f.nativeElement, 'Cambiar la declaración')!.click()
    await esperar(f)
    expect(texto(f)).toContain('reemplaza a la anterior')
    await elegir(f, 'Por qué es beneficiaria', 'CONTROL')
    expect(texto(f)).not.toContain('Participación (%)')
  })
})

describe('SeccionDePaquete · CU-175', () => {
  it('sin aprobar no pide ni ofrece nada que habilitar', async () => {
    configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(SeccionDePaquete, { expediente: expediente() })
    expect(texto(f)).toContain('se habilita cuando el expediente está aprobado')
    expect(boton(f.nativeElement, 'Habilitar paquete')).toBeUndefined()
  })
  it('elegir muestra qué incluye; el retirado no se ofrece; 409 lo explica', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(SeccionDePaquete, { expediente: aprobado({ paquete: null }) })
    http.expectOne(`${GW}/socios/paquetes`).flush({ items: [paquete(), paquete({ paqueteId: 'p-2', nombre: 'Viejo', estado: 'RETIRADO' })], categoriasDisponibles: CATEGORIAS })
    await esperar(f)
    expect(texto(f)).toContain('Productos sin tope · Hasta 1 sucursal · Hasta 3 usuarios')
    expect(texto(f)).not.toContain('Viejo')
    ;(f.nativeElement.querySelector('input[type=radio]') as HTMLInputElement).click()
    await esperar(f)
    boton(f.nativeElement, 'Habilitar paquete')!.click()
    await esperar(f)
    const p = http.expectOne(`${GW}/socios/${SOCIO}/paquete`)
    expect(p.request.body).toEqual({ paqueteId: 'p-1' })
    p.flush(errorApi('AP-CU175-04'), { status: 409, statusText: 'x' })
    await esperar(f)
    expect(texto(f)).toContain('todavía no está aprobado')
  })
})

describe('SeccionDeAccesos · CU-145', () => {
  const URL = `${GW}/socios/${SOCIO}/usuarios`
  it('muestra en qué está cada invitación, la reenvía y quita el acceso solo tras confirmar', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(SeccionDeAccesos, { expediente: aprobado() })
    const lista = { items: [usuario(), usuario({ representanteId: 'r-2', nombre: 'Beto Q.', acceso: { estado: 'ACTIVO' } }), usuario({ representanteId: 'r-3', nombre: 'Viejo R.', estado: 'REVOCADO' })] }
    http.expectOne(URL).flush(lista)
    await esperar(f)
    expect(texto(f)).toContain('Invitación vencida')
    expect(texto(f)).toContain('Ya entra al portal')
    expect(texto(f)).not.toContain('Viejo R.')
    expect([...f.nativeElement.querySelectorAll('button')].filter((b) => b.textContent?.includes('Reenviar')).length).toBe(1)
    boton(f.nativeElement, 'Reenviar invitación')!.click()
    await esperar(f)
    http.expectOne(`${URL}/r-1/reenvio`).flush(usuario({ acceso: { estado: 'INVITACION_PENDIENTE' } }))
    await esperar(f)
    http.expectOne(URL).flush(lista)
    await esperar(f)
    expect(texto(f)).toContain('El enlace anterior ya no sirve')
    boton(f.nativeElement, 'Quitar acceso')!.click()
    await esperar(f)
    http.expectNone(`${URL}/r-1/revocacion`)
    const confirmar = [...document.querySelectorAll('dialog button, [role=dialog] button, [role=alertdialog] button')].find((b) => b.textContent?.trim() === 'Quitar acceso') as HTMLButtonElement
    confirmar.click()
    await esperar(f)
    http.expectOne(`${URL}/r-1/revocacion`).flush(errorApi('AP-CU145-04'), { status: 409, statusText: 'x' })
    await esperar(f)
    expect(texto(f)).toContain('Es la única persona administradora')
  })
  it('identidad sin responder no se muestra como «sin acceso»', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(SeccionDeAccesos, { expediente: aprobado() })
    http.expectOne(URL).flush({ items: [usuario({ acceso: { estado: 'SIN_DATO' } })] })
    await esperar(f)
    expect(texto(f)).toContain('No pudimos consultar su acceso')
    expect(boton(f.nativeElement, 'Reenviar invitación')).toBeUndefined()
  })
})

describe('PantallaDePaquetes · CU-175', () => {
  const URL = `${GW}/socios/paquetes`
  const montada = async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(PantallaDePaquetes, {})
    http.expectOne(URL).flush({ items: [paquete()], categoriasDisponibles: CATEGORIAS })
    await esperar(f)
    return { http, f }
  }
  it('crea con topes vacíos como «sin tope» y pide una categoría si no son todas', async () => {
    const { http, f } = await montada()
    expect(texto(f)).toContain('4 negocios lo tienen')
    boton(f.nativeElement, 'Nuevo paquete')!.click()
    await esperar(f)
    await escribir(f, 'Código', 'inicial')
    await escribir(f, 'Nombre', 'Inicial')
    await escribir(f, 'Descripción', 'Para empezar')
    await escribir(f, 'Productos', '0')
    const casilla = (t: string) => [...f.nativeElement.querySelectorAll('ap-casilla')].find((c) => c.textContent?.includes(t))!.querySelector('input') as HTMLInputElement
    casilla('todas las categorías').click()
    await esperar(f)
    boton(f.nativeElement, 'Guardar paquete')!.click()
    await esperar(f)
    http.expectNone(URL)
    expect(texto(f)).toContain('Un número entero desde 1, o vacío.')
    expect(texto(f)).toContain('Elegí al menos una categoría.')
    await escribir(f, 'Productos', '20')
    casilla('Hogar').click()
    casilla('Chat con clientes').click()
    await esperar(f)
    boton(f.nativeElement, 'Guardar paquete')!.click()
    await esperar(f)
    expect(http.expectOne(URL).request.body).toEqual({ codigo: 'INICIAL', nombre: 'Inicial', descripcion: 'Para empezar', maxProductos: 20, maxSucursales: null, maxUsuarios: null, incluyeChat: true, incluyePublicidad: false, incluyeImportacion: false, todasLasCategorias: false, categorias: ['HOGAR'] })
  })
  it('editar avisa a cuántos negocios alcanza, manda la versión y explica el conflicto', async () => {
    const { http, f } = await montada()
    boton(f.nativeElement, 'Editar paquete')!.click()
    await esperar(f)
    expect(texto(f)).toContain('alcanza a los 4 negocios')
    boton(f.nativeElement, 'Guardar paquete')!.click()
    await esperar(f)
    const p = http.expectOne(`${URL}/p-1`)
    expect(p.request.body).toMatchObject({ version: 2, estado: 'ACTIVO', maxSucursales: 1 })
    p.flush(errorApi('AP-CU175-02'), { status: 409, statusText: 'x' })
    await esperar(f)
    expect(texto(f)).toContain('Otra persona editó este paquete')
  })
})
