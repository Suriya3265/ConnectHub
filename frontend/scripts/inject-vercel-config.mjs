import { writeFile } from 'node:fs/promises';
import { resolve } from 'node:path';

const configuredApiUrl = process.env.CONNECTHUB_API_URL?.trim();
if (!configuredApiUrl) {
  throw new Error('Set CONNECTHUB_API_URL in Vercel to the public HTTPS origin of the ConnectHub backend.');
}

const apiUrl = new URL(configuredApiUrl);
if (apiUrl.protocol !== 'https:' || apiUrl.username || apiUrl.password
  || (apiUrl.pathname !== '/' && apiUrl.pathname !== '') || apiUrl.search || apiUrl.hash) {
  throw new Error('CONNECTHUB_API_URL must be a public HTTPS origin, such as https://connecthub-api.example.com.');
}

const apiBaseUrl = apiUrl.origin;
const socketUrl = new URL('/ws', apiBaseUrl);
socketUrl.protocol = 'wss:';

const configFile = resolve('dist/connecthub/browser/runtime-config.js');
const config = { apiBaseUrl, webSocketUrl: socketUrl.toString() };
await writeFile(configFile, `window.connectHubConfig = Object.freeze(${JSON.stringify(config)});\n`, 'utf8');
console.log(`Wrote Vercel runtime configuration for ${apiUrl.host}.`);
