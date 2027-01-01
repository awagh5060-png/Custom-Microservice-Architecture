// A small target server for the gateway to proxy to. Run with: node server.js
// Every path echoes the request. /slow?ms=3000 answers late and /status/503 answers with that status.
const http = require('node:http')

const port = Number(process.env.PORT) || 9000

http.createServer((request, response) => {
  const url = new URL(request.url, 'http://localhost')
  let body = ''
  request.setEncoding('utf8')
  request.on('data', (chunk) => {
    body += chunk
    if (body.length > 1_000_000) request.destroy()
  })
  request.on('end', () => {
    const wanted = url.pathname.match(/\/status\/([2-5]\d\d)$/)
    const delay = url.pathname.endsWith('/slow') ? Math.min(Number(url.searchParams.get('ms')) || 3000, 60000) : 0
    setTimeout(() => {
      response.writeHead(wanted ? Number(wanted[1]) : 200, { 'Content-Type': 'application/json' })
      response.end(JSON.stringify({
        method: request.method,
        path: url.pathname,
        query: url.search,
        headers: request.headers,
        body,
        time: new Date().toISOString(),
      }))
    }, delay)
    console.log(request.method, request.url)
  })
}).listen(port, '127.0.0.1', () => console.log(`Sample target on http://localhost:${port}`))
