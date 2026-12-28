import http from 'node:http';
import net from 'node:net';

const PROXY_PORT = Number(process.env.PROXY_PORT ?? 8095);
const WEB_PORT = Number(process.env.WEB_PORT ?? 3095);
const SERVER_PORT = Number(process.env.SERVER_PORT ?? 4095);

function isBackendPath(url = '') {
  return (
    url.startsWith('/api/') ||
    url === '/api' ||
    url.startsWith('/download/') ||
    url.startsWith('/socket.io/') ||
    url.startsWith('/socket.io?') ||
    url === '/health'
  );
}

const proxy = http.createServer((req, res) => {
  const targetPort = isBackendPath(req.url) ? SERVER_PORT : WEB_PORT;
  const headers = { ...req.headers, host: req.headers.host ?? `127.0.0.1:${targetPort}` };

  const upstreamReq = http.request(
    {
      hostname: '127.0.0.1',
      port: targetPort,
      path: req.url,
      method: req.method,
      headers
    },
    (upstreamRes) => {
      res.writeHead(upstreamRes.statusCode ?? 502, upstreamRes.headers);
      upstreamRes.pipe(res);
    }
  );

  upstreamReq.on('error', (err) => {
    if (!res.headersSent) {
      res.writeHead(502, { 'Content-Type': 'text/plain' });
    }
    res.end(`Upstream unavailable: ${err.message}`);
  });

  req.pipe(upstreamReq);
});

proxy.on('upgrade', (req, clientSocket, head) => {
  const targetPort = isBackendPath(req.url) ? SERVER_PORT : WEB_PORT;
  const upstreamSocket = net.connect(targetPort, '127.0.0.1', () => {
    const headerLines = [`${req.method} ${req.url} HTTP/${req.httpVersion}`];
    for (let i = 0; i < req.rawHeaders.length; i += 2) {
      headerLines.push(`${req.rawHeaders[i]}: ${req.rawHeaders[i + 1]}`);
    }
    upstreamSocket.write(headerLines.join('\r\n') + '\r\n\r\n');
    if (head.length > 0) upstreamSocket.write(head);
    upstreamSocket.pipe(clientSocket);
    clientSocket.pipe(upstreamSocket);
  });

  upstreamSocket.on('error', () => clientSocket.destroy());
  clientSocket.on('error', () => upstreamSocket.destroy());
});

proxy.listen(PROXY_PORT, '127.0.0.1', () => {
  console.log(`Reverse proxy listening on http://127.0.0.1:${PROXY_PORT} -> web:${WEB_PORT}, api:${SERVER_PORT}`);
});
