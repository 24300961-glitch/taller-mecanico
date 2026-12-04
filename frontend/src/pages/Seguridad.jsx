import { useState } from 'react';
import Layout from '../components/Layout.jsx';
import { registrarPasskey } from '../webauthn.js';

export default function Seguridad() {
  const [nombre, setNombre] = useState('Windows Hello');
  const [cargando, setCargando] = useState(false);
  const [mensaje, setMensaje] = useState(null);

  const registrar = async (ev) => {
    ev.preventDefault();
    setCargando(true);
    setMensaje(null);
    try {
      await registrarPasskey(nombre);
      setMensaje({ tipo: 'success', texto: 'Windows Hello quedó registrado. Ya puedes usar el PIN de esta laptop para iniciar sesión.' });
    } catch (error) {
      setMensaje({ tipo: 'danger', texto: error.message || 'No se pudo registrar Windows Hello.' });
    } finally {
      setCargando(false);
    }
  };

  return (
    <Layout titulo="Seguridad" subtitulo="Métodos de inicio de sesión">
      <div className="data-card shadow-sm">
        <div className="card-header">
          <h2 className="h6 fw-bold mb-0">Configurar Windows Hello</h2>
        </div>
        <div className="p-3 p-md-4">
          <p>
            Registra esta laptop para iniciar sesión con Windows Hello. Al entrar, Windows te pedirá tu PIN o biometría.
            El PIN se verifica en tu dispositivo y no se envía al taller.
          </p>
          <p className="small text-muted">Puedes seguir entrando con tu contraseña o con el código enviado a tu correo.</p>
          {mensaje && <div className={`alert alert-${mensaje.tipo}`} role="status">{mensaje.texto}</div>}
          <form onSubmit={registrar} className="row g-3 align-items-end">
            <div className="col-md-7">
              <label htmlFor="nombrePasskey" className="form-label">Nombre para reconocer este dispositivo</label>
              <input id="nombrePasskey" className="form-control" maxLength="100" value={nombre}
                onChange={(ev) => setNombre(ev.target.value)} required />
            </div>
            <div className="col-md-auto">
              <button className="btn btn-accent" type="submit" disabled={cargando}>
                {cargando ? 'Esperando a Windows...' : 'Registrar Windows Hello'}
              </button>
            </div>
          </form>
        </div>
      </div>
    </Layout>
  );
}
