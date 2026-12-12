// Browser acceptance helper only. No dependencies, no production endpoint or fetch override.
// Start after REST on 18080: node src/test/js/delayed-response-proxy.mjs
// POST /__test/release-old, then POST /__test/release-new to release captured polls.
import http from 'node:http';
let firstId = null, oldHeld = null, oldReleased = false, newReleased = false;
const newHeld = [];
function deliver(item) {
  item.response.writeHead(item.status,item.headers); item.response.end(item.body);
}
const server = http.createServer((request,response) => {
  if (request.method === 'POST' && request.url === '/__test/release-old') {
    oldReleased = true; if (oldHeld) { deliver(oldHeld); oldHeld = null; }
    response.end('released old response'); return;
  }
  if (request.method === 'POST' && request.url === '/__test/release-new') {
    newReleased = true; for (const item of newHeld.splice(0)) deliver(item);
    response.end('released new responses'); return;
  }
  if (request.url === '/__test/status') {
    response.setHeader('Content-Type','application/json');
    response.end(JSON.stringify({oldHeld:!!oldHeld,oldReleased,newHeld:newHeld.length,newReleased})); return;
  }
  const upstream = http.request({hostname:'127.0.0.1',port:18080,path:request.url,method:request.method,headers:{...request.headers,host:'127.0.0.1:18080'}},incoming => {
    const chunks = []; incoming.on('data',chunk => chunks.push(chunk)); incoming.on('end',() => {
      const body = Buffer.concat(chunks);
      const item = {response,status:incoming.statusCode,headers:incoming.headers,body};
      if (request.method === 'POST' && request.url === '/api/analyses' && incoming.statusCode === 202 && !firstId) {
        firstId = JSON.parse(body.toString()).reportId;
      }
      if (request.url.startsWith('/api/reports/')) {
        if (request.url.endsWith(firstId) && !oldReleased && !oldHeld) { oldHeld = item; console.log('Held original report poll'); return; }
        if (!request.url.endsWith(firstId) && !newReleased) { newHeld.push(item); console.log('Held newer report poll'); return; }
      }
      deliver(item);
    });
  });
  upstream.on('error',() => { response.writeHead(502); response.end('Test upstream unavailable'); });
  request.pipe(upstream);
});
server.listen(18082,'127.0.0.1',() => console.log('Delayed-response acceptance proxy on 127.0.0.1:18082'));
