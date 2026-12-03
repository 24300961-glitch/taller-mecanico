import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { api, fechaCorta, texto } from '../api.js';
import { useAuth } from '../auth.jsx';
import Layout from '../components/Layout.jsx';
import ComboTaller from '../components/ComboTaller.jsx';
import { Alerta, BotonCargando, Campo, enfocarPrimerError, Modal, useAlerta, useToasts } from '../components/ui.jsx';
import { EstadoOrdenBadge, aIso, ahoraLocal, moneda } from '../components/ordenes.jsx';

const VACIO = {
  clienteId: '', vehiculoId: '', tallerId: '', fechaEntrada: '', fechaSalidaEstimada: '',
  kilometraje: '', nivelCombustible: '', sintomas: '',
};

export default function Ordenes() {
  const { tienePermiso } = useAuth();
  const P = { registrar: tienePermiso('ORDENES_REGISTRAR'), evidencia: tienePermiso('ORDENES_EVIDENCIA') };
  const [q, setQ] = useState('');
  const [estado, setEstado] = useState('');
  const [pagina, setPagina] = useState(0);
  const [modelo, setModelo] = useState({ contenido: [], total: 0, totalPaginas: 0, alcancePropio: false });
  const [ocupado, setOcupado] = useState(false);
  const [estadosCatalogo, setEstadosCatalogo] = useState([]);
  const [niveles, setNiveles] = useState([]);
  const general = useAlerta();
  const { push, zona } = useToasts();

  const [modal, setModal] = useState(false);
  const [form, setForm] = useState(VACIO);
  const [errores, setErrores] = useState({});
  const [talleres, setTalleres] = useState([]);
  const [vehiculos, setVehiculos] = useState([]);
  const [guardando, setGuardando] = useState(false);
  const [fotos, setFotos] = useState([]);
  const fotosRef = useRef(null);
  const modalM = useAlerta();

  const [propTexto, setPropTexto] = useState('');
  const [sugerencias, setSugerencias] = useState([]);
  const [listaAbierta, setListaAbierta] = useState(false);
  const [errorProp, setErrorProp] = useState('');
  const timer = useRef(null);
  const secuencia = useRef(0);

  const buscar = async (indice) => {
    const p = indice === undefined ? pagina : indice;
    setOcupado(true);
    try {
      const params = new URLSearchParams({ page: String(p), size: '20' });
      if (estado) params.set('estado', estado);
      if (q.trim()) params.set('q', q.trim());
      const data = await api(`/api/ordenes?${params.toString()}`);
      setModelo(data);
      setPagina(data.pagina || 0);
    } catch (e) {
      general.mostrarError(e);
      setModelo({ contenido: [], total: 0, totalPaginas: 0, alcancePropio: false });
    } finally {
      setOcupado(false);
    }
  };

  useEffect(() => {
    api('/api/ordenes/catalogo')
      .then((c) => { setEstadosCatalogo(c.estados || []); setNiveles(c.nivelesCombustible || []); })
      .catch(() => {});
    buscar(0);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const buscarClientes = async (t) => {
    const n = ++secuencia.current;
    try {
      const data = await api(`/api/clientes?q=${encodeURIComponent(t)}&incluirInactivos=false`);
      if (secuencia.current !== n) return;
      setSugerencias(data || []);
      setListaAbierta(true);
    } catch (e) {
      if (secuencia.current !== n) return;
      setSugerencias([]);
      setListaAbierta(true);
    }
  };

  const escribirProp = (v) => {
    setPropTexto(v);
    setForm((f) => ({ ...f, clienteId: '', vehiculoId: '' }));
    setVehiculos([]);
    setErrorProp('');
    if (timer.current) clearTimeout(timer.current);
    if (v.length < 2) { setListaAbierta(false); return; }
    timer.current = setTimeout(() => buscarClientes(v), 250);
  };

  const elegirCliente = async (c) => {
    setPropTexto(`${c.nombreCompleto} (#${c.id})`);
    setListaAbierta(false);
    setErrorProp('');
    setForm((f) => ({ ...f, clienteId: String(c.id), vehiculoId: '' }));
    try {
      const vs = await api(`/api/vehiculos?clienteId=${c.id}&incluirInactivos=false`);
      setVehiculos(vs || []);
    } catch (e) {
      setVehiculos([]);
    }
  };

  const abrirAlta = async () => {
    setForm({ ...VACIO, fechaEntrada: ahoraLocal() });
    setErrores({});
    setFotos([]);
    if (fotosRef.current) fotosRef.current.value = '';
    modalM.limpiar();
    setPropTexto('');
    setSugerencias([]);
    setListaAbierta(false);
    setErrorProp('');
    setVehiculos([]);
    try {
      const data = await api('/api/talleres/activos');
      setTalleres(data || []);
    } catch (e) {
      modalM.mostrarError(e);
      return;
    }
    setModal(true);
  };

  const elegirVehiculo = (id) => {
    const v = vehiculos.find((x) => String(x.id) === String(id));
    setForm((f) => ({
      ...f,
      vehiculoId: id,
      tallerId: f.tallerId || (v && v.tallerId ? String(v.tallerId) : ''),
      kilometraje: f.kilometraje || (v && v.kilometraje != null ? String(v.kilometraje) : ''),
    }));
  };

  const guardar = async () => {
    modalM.limpiar();
    const e = {};
    if (!form.clienteId) e.clienteId = 'Selecciona el cliente de la lista.';
    if (!form.vehiculoId) e.vehiculoId = 'Selecciona el vehículo del cliente.';
    if (!form.tallerId) e.tallerId = 'Selecciona el taller que recibe el vehículo.';
    if (!form.fechaEntrada) e.fechaEntrada = 'Registra la fecha y hora de entrada.';
    if (form.kilometraje !== '' && (!/^\d+$/.test(form.kilometraje) || Number(form.kilometraje) < 0))
      e.kilometraje = 'El kilometraje debe ser un entero mayor o igual a cero.';
    const invalida = fotos.find((f) => {
      const ext = (f.name.split('.').pop() || '').toLowerCase();
      return !['jpg', 'jpeg', 'png', 'webp'].includes(ext) || f.size > 15 * 1024 * 1024;
    });
    if (invalida) e.fotos = 'Cada fotografía debe ser JPG, PNG o WebP de hasta 15 MB.';
    setErrores(e);
    if (!form.clienteId) setErrorProp('Elige un cliente de la lista.');
    if (Object.keys(e).length > 0) {
      modalM.mostrar('danger', 'Corrige los campos marcados antes de continuar.');
      push('Corrige los campos marcados antes de continuar.', false);
      enfocarPrimerError();
      return;
    }
    setGuardando(true);
    try {
      const datos = {
        clienteId: Number(form.clienteId),
        vehiculoId: Number(form.vehiculoId),
        tallerId: Number(form.tallerId),
        fechaEntrada: aIso(form.fechaEntrada),
        fechaSalidaEstimada: aIso(form.fechaSalidaEstimada),
        kilometraje: form.kilometraje === '' ? null : Number(form.kilometraje),
        nivelCombustible: form.nivelCombustible || null,
        sintomas: form.sintomas.trim() || null,
      };
      const r = await api('/api/ordenes', { method: 'POST', body: datos });
      // Las fotografías iniciales se adjuntan como evidencia de ingreso solo si el alta terminó bien.
      let fallidas = 0;
      if (fotos.length > 0 && r.id && P.evidencia) {
        for (const f of fotos) {
          try {
            const fd = new FormData();
            fd.append('tipo', 'INGRESO');
            fd.append('archivo', f);
            await api(`/api/ordenes/${r.id}/evidencias`, { method: 'POST', body: fd });
          } catch {
            fallidas += 1;
          }
        }
      }
      const mensaje = fallidas > 0
        ? `${r.message} No se pudieron adjuntar ${fallidas} de ${fotos.length} fotografía(s).`
        : r.message;
      setModal(false);
      push(mensaje, fallidas === 0);
      general.mostrar(fallidas === 0 ? 'success' : 'warning', mensaje);
      await buscar(0);
    } catch (err) {
      modalM.mostrarError(err);
      if (err.data && err.data.errores) {
        const porCampo = {};
        Object.keys(err.data.errores).forEach((k) => { porCampo[k] = err.data.errores[k]; });
        setErrores(porCampo);
      }
    } finally {
      setGuardando(false);
    }
  };

  const set = (k) => (e) => setForm((f) => ({ ...f, [k]: e.target.value }));

  return (
    <Layout titulo="Órdenes de reparación" subtitulo="Recepciones, diagnóstico, cierre y trazabilidad">
      {general.alerta && (
        <Alerta tipo={general.alerta.tipo} mensaje={general.alerta.mensaje} detalles={general.alerta.detalles} onCerrar={general.limpiar} />
      )}
      <div className="data-card shadow-sm mb-4">
        <div className="card-header">
          <form className="row g-2 align-items-center" noValidate onSubmit={(ev) => { ev.preventDefault(); buscar(0); }}>
            <div className="col-md">
              <label htmlFor="qOrden" className="visually-hidden">Buscar orden</label>
              <input
                type="search" id="qOrden" className="form-control" maxLength="100"
                placeholder="Folio, cliente o placa" value={q} onChange={(e) => setQ(e.target.value)}
              />
            </div>
            <div className="col-md-3">
              <label htmlFor="estadoOrden" className="visually-hidden">Estado</label>
              <select id="estadoOrden" className="form-select" value={estado} onChange={(e) => setEstado(e.target.value)}>
                <option value="">Todos los estados</option>
                {estadosCatalogo.map((s) => (
                  <option key={s.valor} value={s.valor}>{s.etiqueta}</option>
                ))}
              </select>
            </div>
            <div className="col-auto">
              <BotonCargando type="submit" className="btn btn-outline-primary" cargando={ocupado} textoCargando="Buscando...">
                Buscar
              </BotonCargando>
            </div>
            {P.registrar && (
              <div className="col-auto">
                <button type="button" className="btn btn-accent" onClick={abrirAlta}>+ Nueva orden</button>
              </div>
            )}
          </form>
        </div>
        <div className="table-responsive">
          <table className="table table-hover align-middle mb-0">
            <thead>
              <tr>
                <th>Folio</th>
                <th>Estado</th>
                <th>Cliente</th>
                <th>Vehículo</th>
                <th>Taller</th>
                <th>Técnico</th>
                <th>Entrada</th>
                <th className="text-end">Total</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {modelo.contenido.length === 0 && (
                <tr>
                  <td colSpan="9" className="empty-state">
                    {ocupado ? 'Cargando…' : 'Sin órdenes que coincidan con el filtro.'}
                  </td>
                </tr>
              )}
              {modelo.contenido.map((o) => (
                <tr key={o.id}>
                  <td className="fw-semibold">{o.folio}</td>
                  <td><EstadoOrdenBadge estado={o.estado} /></td>
                  <td className="small">{texto(o.cliente)}</td>
                  <td className="small">
                    <div>{texto(o.vehiculo)}</div>
                    <div className="text-muted">{o.placa ? `Placas ${o.placa}` : ''}</div>
                  </td>
                  <td className="small">{texto(o.taller)}</td>
                  <td className="small">{texto(o.tecnico, 'Sin asignar')}</td>
                  <td className="small">{fechaCorta(o.fechaEntrada)}</td>
                  <td className="text-end small">{o.total == null ? '—' : moneda(o.total)}</td>
                  <td className="text-end">
                    <Link className="btn btn-sm btn-outline-primary" to={`/ordenes/${o.id}`}>Ver</Link>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        <div className="px-3 py-2 d-flex justify-content-between align-items-center small text-muted border-top">
          <span>
            {modelo.total} orden(es){modelo.alcancePropio ? ' · solo las asignadas a ti' : ''}
          </span>
          <span className="d-flex gap-2">
            <button type="button" className="btn btn-sm btn-outline-secondary" disabled={ocupado || pagina <= 0} onClick={() => buscar(pagina - 1)}>
              Anterior
            </button>
            <span className="align-self-center">Página {(modelo.pagina || 0) + 1} de {Math.max(modelo.totalPaginas || 1, 1)}</span>
            <button type="button" className="btn btn-sm btn-outline-secondary" disabled={ocupado || pagina >= (modelo.totalPaginas || 1) - 1} onClick={() => buscar(pagina + 1)}>
              Siguiente
            </button>
          </span>
        </div>
      </div>

      <Modal
        abierto={modal}
        grande
        titulo="Nueva orden de reparación"
        onCerrar={() => setModal(false)}
        onSubmit={guardar}
        pie={
          <BotonCargando type="submit" className="btn btn-accent" cargando={guardando} textoCargando="Registrando...">
            Registrar orden
          </BotonCargando>
        }
      >
        {modalM.alerta && (
          <Alerta tipo={modalM.alerta.tipo} mensaje={modalM.alerta.mensaje} detalles={modalM.alerta.detalles} onCerrar={modalM.limpiar} />
        )}
        <div className="mb-3 position-relative">
          <label htmlFor="ordenCliente" className="form-label">Cliente *</label>
          <input
            id="ordenCliente" autoComplete="off" role="combobox" aria-expanded={listaAbierta}
            className={`form-control${errorProp ? ' is-invalid' : ''}`}
            placeholder="Escribe al menos 2 letras para buscar"
            value={propTexto}
            onChange={(e) => escribirProp(e.target.value)}
            onBlur={() => setTimeout(() => setListaAbierta(false), 120)}
          />
          {errorProp && <div className="invalid-feedback d-block">{errorProp}</div>}
          {listaAbierta && (
            <ul role="listbox" className="list-group lista-sugerencias shadow">
              {sugerencias.length === 0 && (
                <li className="list-group-item small text-muted">
                  {propTexto ? `Ningún cliente coincide con "${propTexto}".` : 'No hay clientes activos.'}
                </li>
              )}
              {sugerencias.map((c) => (
                <li
                  key={c.id} role="option"
                  className="list-group-item list-group-item-action"
                  onMouseDown={(ev) => { ev.preventDefault(); elegirCliente(c); }}
                >
                  <div className="fw-semibold">{c.nombreCompleto} (#{c.id})</div>
                  <div className="small text-muted">{c.email ? `${c.email} · ${c.telefono || ''}` : `Cliente #${c.id}`}</div>
                </li>
              ))}
            </ul>
          )}
        </div>
        <Campo label="Vehículo del cliente" required htmlFor="ordenVehiculo" error={errores.vehiculoId} className="mb-3">
          <select
            id="ordenVehiculo" className={`form-select${errores.vehiculoId ? ' is-invalid' : ''}`}
            value={form.vehiculoId} onChange={(e) => elegirVehiculo(e.target.value)}
            disabled={!form.clienteId}
          >
            <option value="">{form.clienteId ? 'Selecciona un vehículo' : 'Primero elige un cliente'}</option>
            {vehiculos.map((v) => (
              <option key={v.id} value={v.id}>
                {v.marca} {v.modelo} {v.anio} · {v.placa}{v.vin ? ` · ${v.vin}` : ''}
              </option>
            ))}
          </select>
          {form.clienteId && vehiculos.length === 0 && (
            <div className="form-text text-warning">Este cliente no tiene vehículos activos registrados.</div>
          )}
        </Campo>
        <div className="mb-3">
          <ComboTaller
            opciones={talleres} valor={form.tallerId}
            onChange={(id) => setForm((f) => ({ ...f, tallerId: id }))}
            etiqueta="Taller que recibe el vehículo *" error={errores.tallerId}
          />
        </div>
        <div className="row g-3">
          <div className="col-md-6">
            <Campo label="Fecha y hora de entrada" required htmlFor="ordenEntrada" error={errores.fechaEntrada}>
              <input id="ordenEntrada" type="datetime-local" className={`form-control${errores.fechaEntrada ? ' is-invalid' : ''}`} value={form.fechaEntrada} onChange={set('fechaEntrada')} />
            </Campo>
          </div>
          <div className="col-md-6">
            <Campo label="Fecha estimada de salida" htmlFor="ordenSalidaEst">
              <input id="ordenSalidaEst" type="datetime-local" className="form-control" value={form.fechaSalidaEstimada} onChange={set('fechaSalidaEstimada')} />
            </Campo>
          </div>
          <div className="col-md-4">
            <Campo label="Kilometraje" htmlFor="ordenKm" error={errores.kilometraje}>
              <input id="ordenKm" type="number" min="0" step="1" inputMode="numeric" className={`form-control${errores.kilometraje ? ' is-invalid' : ''}`} value={form.kilometraje} onChange={set('kilometraje')} />
            </Campo>
          </div>
          <div className="col-md-4">
            <Campo label="Nivel de combustible" htmlFor="ordenNivel">
              <select id="ordenNivel" className="form-select" value={form.nivelCombustible} onChange={set('nivelCombustible')}>
                <option value="">Sin registrar</option>
                {niveles.map((n) => <option key={n.valor} value={n.valor}>{n.etiqueta}</option>)}
              </select>
            </Campo>
          </div>
          <div className="col-12">
            <Campo label="Síntomas reportados" htmlFor="ordenSintomas" error={errores.sintomas}>
              <textarea id="ordenSintomas" rows="3" maxLength="1000" className="form-control" placeholder="Describe lo que reporta el cliente" value={form.sintomas} onChange={set('sintomas')} />
            </Campo>
          </div>
          {P.evidencia && (
            <div className="col-12">
              <Campo label="Fotografías iniciales del vehículo" htmlFor="ordenFotos" error={errores.fotos}>
                <input
                  id="ordenFotos" ref={fotosRef} type="file" multiple
                  accept="image/jpeg,image/png,image/webp,.jpg,.jpeg,.png,.webp"
                  className={`form-control${errores.fotos ? ' is-invalid' : ''}`}
                  onChange={(e) => setFotos(Array.from(e.target.files || []))}
                />
                <div className="form-text">
                  JPG, PNG o WebP de hasta 15 MB cada una. Se adjuntan como evidencia de ingreso; se exige al menos una para enviar a diagnóstico.
                </div>
                {fotos.length > 0 && (
                  <div className="small text-muted">{fotos.length} fotografía(s) seleccionada(s).</div>
                )}
              </Campo>
            </div>
          )}
        </div>
        <div className="alert alert-info small mb-0">
          La orden se crea en estado <strong>Recibida</strong>. No se permite más de una orden activa por cliente y vehículo el mismo día.
        </div>
      </Modal>
      {zona}
    </Layout>
  );
}
