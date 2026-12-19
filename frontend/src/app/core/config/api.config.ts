const isAngularDevServer =
  typeof window !== 'undefined' && window.location.port === '4200';

export const API_BASE_URL = isAngularDevServer ? 'http://localhost:8080' : '';

export const WS_BROKER_URL = isAngularDevServer
  ? 'ws://localhost:8080/ws'
  : typeof window !== 'undefined'
    ? `${window.location.protocol === 'https:' ? 'wss:' : 'ws:'}//${window.location.host}/ws`
    : 'ws://localhost:8080/ws';