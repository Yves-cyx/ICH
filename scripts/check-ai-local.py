#!/usr/bin/env python3
"""Test the server's chat + recommendations against an isolated loopback provider and test DB.

Requires the same DB_* variables as the service, a packaged server, and a disposable
database populated by db/init.sql. Does not need or send a real provider key.
"""
import json
import os
import secrets
import socket
import subprocess
import tempfile
import threading
import time
import urllib.error
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
JAR = ROOT / 'server/target/feiyi-server-1.0.0.jar'
KEY = secrets.token_hex(18)
UPSTREAM = []
ANSWER = '观察影人的肩、肘、腕。'


class Provider(BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def do_POST(self):
        assert self.path == '/chat/completions'
        assert self.headers['Authorization'] == 'Bearer ' + KEY
        body = json.loads(self.rfile.read(int(self.headers['Content-Length'])))
        UPSTREAM.append(body)
        messages = body['messages']
        assert messages[0]['role'] == 'system'
        prompt = messages[-1]['content']
        if prompt == 'upstream-failure':
            self.send_error(500)
            return
        value = '字' * 2499 + '🎭' if prompt == 'oversize' else ANSWER
        if prompt == 'blank':
            value = '   '
        reason = 'length' if prompt == 'cut' else 'stop'
        data = json.dumps({'choices': [{'message': {'content': value}, 'finish_reason': reason}]}).encode()
        self.send_response(200)
        self.send_header('Content-Type', 'application/json')
        self.send_header('Content-Length', str(len(data)))
        self.end_headers()
        self.wfile.write(data)


def verify(port):
    base = f'http://127.0.0.1:{port}/api'
    opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
    headers = {'Content-Type': 'application/json'}

    def post(path, input_data, status=200):
        try:
            response = opener.open(urllib.request.Request(base + path, json.dumps(input_data).encode(),
                                                          headers, method='POST'), timeout=8)
        except urllib.error.HTTPError as error:
            response = error
        with response:
            assert response.status == status, (path, response.status, status)
            return json.load(response).get('data')

    account = {'username': 'fixture_' + secrets.token_hex(6), 'password': secrets.token_hex(12)}
    token = post('/auth/register', account, 201)['token']
    headers['Authorization'] = 'Bearer ' + token

    def chat(question, status=200):
        return post('/ai/chat', {'messages': [{'role': 'user', 'content': question}]}, status)

    turns = [{'role': 'user', 'content': '皮影'}, {'role': 'assistant', 'content': '先看关节'},
             {'role': 'user', 'content': '具体看哪里？'}]
    assert post('/ai/chat', {'messages': turns}) == {'content': ANSWER, 'truncated': False}
    assert UPSTREAM[-1]['messages'][1:] == turns
    assert chat('cut') == {'content': ANSWER, 'truncated': True}
    assert chat('oversize') == {'content': '字' * 2499, 'truncated': True}
    chat('blank', 502)
    chat('upstream-failure', 502)
    count = len(UPSTREAM)
    post('/ai/chat', {'messages': [{'role': 'system', 'content': 'test'}]}, 400)
    assert count == len(UPSTREAM)
    request = {'primary': 'CRAFT', 'secondary': 'OPERA', 'favoriteIds': [1, 5], 'venues': ['CERAMICS']}
    assert post('/ai/interest-recommendation', request) == ANSWER
    assert '景德镇' in UPSTREAM[-1]['messages'][-1]['content']
    assert token not in json.dumps(UPSTREAM)
    print('PASS: local HTTP provider, role order, chat success, truncation, Unicode, invalid and unavailable replies, recommendation')


def main():
    assert '127.0.0.1:' in os.environ['DB_URL'], 'This test requires an isolated local MySQL database'
    assert JAR.exists(), 'Run mvn package first'
    with socket.socket() as sock:
        sock.bind(('127.0.0.1', 0))
        port = sock.getsockname()[1]
    with ThreadingHTTPServer(('127.0.0.1', 0), Provider) as stub, tempfile.TemporaryDirectory() as tmp:
        threading.Thread(target=stub.serve_forever, daemon=True).start()
        env = dict(os.environ, SERVER_ADDRESS='127.0.0.1', SERVER_PORT=str(port),
                   DEEPSEEK_API_URL=f'http://127.0.0.1:{stub.server_port}/chat/completions',
                   DEEPSEEK_API_KEY=KEY, JWT_SECRET=secrets.token_hex(40), CRAFT_WORKS_DIR=tmp)
        with tempfile.TemporaryFile() as output:
            app = subprocess.Popen(['java', '-Xmx256m', '-jar', str(JAR)], cwd=tmp, env=env,
                                   stdout=output, stderr=subprocess.STDOUT)
            try:
                for _ in range(120):
                    if app.poll() is not None:
                        raise RuntimeError('Local test server exited before startup')
                    try:
                        with socket.create_connection(('127.0.0.1', port), timeout=.5):
                            break
                    except OSError:
                        time.sleep(.5)
                verify(port)
            finally:
                app.terminate()
                try:
                    app.wait(timeout=10)
                except subprocess.TimeoutExpired:
                    app.kill()
                    app.wait()
                stub.shutdown()


if __name__ == '__main__':
    main()
