import { createReadStream } from 'node:fs';
import { stat } from 'node:fs/promises';
import { createServer } from 'node:http';
import { extname, join, resolve, sep } from 'node:path';
import { fileURLToPath } from 'node:url';

const PORT = 4174;
const web = fileURLToPath(new URL('../../', import.meta.url));
const versions = { before: resolve(web, 'sites/before'), now: resolve(web, 'dist') };
const types = {
  '.css': 'text/css; charset=utf-8',
  '.html': 'text/html; charset=utf-8',
  '.ico': 'image/x-icon',
  '.js': 'text/javascript; charset=utf-8',
  '.png': 'image/png',
  '.svg': 'image/svg+xml',
  '.webmanifest': 'application/manifest+json',
  '.webp': 'image/webp',
};

let served = 'now';

async function isFile(path) {
  try {
    return (await stat(path)).isFile();
  } catch {
    return false;
  }
}

function say(response, status, words) {
  response.writeHead(status, { 'content-type': 'text/plain; charset=utf-8' });
  response.end(words);
}

async function serveVersion(response, version) {
  if (!Object.hasOwn(versions, version)) {
    say(response, 400, `There is no version called "${version}"`);
    return;
  }
  if (!(await isFile(join(versions[version], 'index.html')))) {
    say(response, 500, `The "${version}" site is not built: ${versions[version]} has no index.html`);
    return;
  }
  served = version;
  console.log(`dewidebug [update-server] now serving version=${version}`);
  say(response, 200, version);
}

async function sendFile(response, pathname) {
  const root = versions[served];
  const wanted = decodeURIComponent(pathname.endsWith('/') ? `${pathname}index.html` : pathname);
  const path = resolve(root, `.${wanted}`);
  if (!path.startsWith(root + sep) || !(await isFile(path))) {
    say(response, 404, 'Not found');
    return;
  }
  response.writeHead(200, {
    'content-type': types[extname(path)] ?? 'application/octet-stream',
    'cache-control': 'max-age=600',
  });
  createReadStream(path).pipe(response);
}

const server = createServer((request, response) => {
  const url = new URL(request.url ?? '/', `http://localhost:${PORT}`);
  if (url.pathname === '/ready') {
    response.writeHead(204).end();
    return;
  }
  const work =
    request.method === 'POST' && url.pathname === '/serve'
      ? serveVersion(response, url.searchParams.get('version') ?? '')
      : sendFile(response, url.pathname);
  work.catch((error) => {
    console.error('dewidebug [update-server] failed', error);
    if (response.headersSent) response.destroy();
    else say(response, 500, 'The test server failed');
  });
});

server.listen(PORT, () => console.log(`dewidebug [update-server] listening port=${PORT}`));
