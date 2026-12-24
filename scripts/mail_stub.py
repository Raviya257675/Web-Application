"""Stands in for Brevo in tests: keeps emails in memory and shows them at /messages. Sends nothing."""
import json
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

messages = []


class Handler(BaseHTTPRequestHandler):
    def reply(self, status, body):
        data = json.dumps(body).encode()
        self.send_response(status)
        self.send_header('Content-Type', 'application/json')
        self.send_header('Content-Length', str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def do_POST(self):
        messages.append(json.loads(self.rfile.read(int(self.headers['Content-Length']))))
        self.reply(201, {'messageId': str(len(messages))})

    def do_GET(self):
        self.reply(200, messages)

    def log_message(self, *args):
        pass


ThreadingHTTPServer(('127.0.0.1', 18090), Handler).serve_forever()
