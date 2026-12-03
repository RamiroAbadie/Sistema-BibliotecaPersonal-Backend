"""
OpenAI falso para desarrollo y pruebas end-to-end (no usar en producción).

Imita POST /v1/responses: valida que el request tenga la forma que manda el
backend (Responses API + imagen + json_schema estricto) y devuelve un borrador
fijo. MOCK_MODE=ok (default) | error | lento | vacio | sinautor.
No guarda ni imprime la imagen ni la clave.
"""
import json
import os
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

MODE = os.environ.get("MOCK_MODE", "ok")

BORRADOR = {
    "esLibro": True,
    "titulo": "El Aleph",
    "autores": [{"nombre": "Jorge Luis Borges", "sexo": "M", "pais": "Argentina"}],
    "sinAutor": False,
    "editoriales": [{"nombre": "Emecé", "pais": "Argentina"}],
    "paginas": 146,
    "paginasFuente": "internet",
    "generos": ["Cuentos", "Fantasía"],
    "observaciones": None,
}


class Handler(BaseHTTPRequestHandler):
    def log_message(self, fmt, *args):  # sin cuerpos ni headers en el log
        print(f"[openai-mock] {self.command} {self.path} -> {args[1] if len(args) > 1 else ''}", flush=True)

    def _send(self, status, body):
        data = json.dumps(body).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def _leer_cuerpo(self):
        if "chunked" in self.headers.get("Transfer-Encoding", ""):
            partes = []
            while True:
                largo = int(self.rfile.readline().split(b";")[0].strip(), 16)
                if largo == 0:
                    self.rfile.readline()
                    return b"".join(partes)
                partes.append(self.rfile.read(largo))
                self.rfile.readline()
        return self.rfile.read(int(self.headers.get("Content-Length", 0)))

    def do_GET(self):
        self._send(200, {"ok": True}) if self.path == "/health" else self._send(404, {})

    def do_POST(self):
        if self.path != "/v1/responses":
            return self._send(404, {"error": {"code": "not_found"}})
        req = json.loads(self._leer_cuerpo() or b"{}")
        if not self.headers.get("Authorization", "").startswith("Bearer "):
            return self._send(401, {"error": {"code": "invalid_api_key", "message": "sin clave"}})
        try:
            contenido = req["input"][0]["content"]
            assert any(c.get("type") == "input_image" and c["image_url"].startswith("data:image/") for c in contenido)
            assert req["text"]["format"]["type"] == "json_schema" and req["text"]["format"]["strict"] is True
        except (KeyError, IndexError, AssertionError, TypeError):
            return self._send(400, {"error": {"code": "invalid_request", "message": "request inesperado"}})

        if MODE == "error":
            return self._send(500, {"error": {"code": "server_error"}})
        if MODE == "lento":
            time.sleep(100)
        busquedas = []
        if any(t.get("type") == "web_search" for t in req.get("tools", [])) and MODE != "vacio":
            # Así se ve en la respuesta real una búsqueda hecha por el modelo
            busquedas = [{"type": "web_search_call", "id": "ws_mock", "status": "completed",
                          "action": {"type": "search", "query": "El Aleph Borges Emecé páginas"}}]
        if MODE == "vacio":
            salida = {**{k: None for k in BORRADOR}, "esLibro": True, "autores": [], "sinAutor": False,
                      "editoriales": [], "generos": [], "observaciones": "La foto está borrosa."}
        elif MODE == "sinautor":
            # Obra sin autor personal (institucional): la IA lo reconoce y no inventa un autor
            salida = {**BORRADOR, "titulo": "Constitución de la Nación Argentina", "autores": [], "sinAutor": True,
                      "editoriales": [{"nombre": "Eudeba", "pais": "Argentina"}], "paginas": 120,
                      "paginasFuente": "foto", "generos": []}
        else:
            salida = BORRADOR
        self._send(200, {
            "id": "resp_mock", "object": "response", "status": "completed",
            "output": busquedas + [{"type": "message", "role": "assistant",
                        "content": [{"type": "output_text", "text": json.dumps(salida, ensure_ascii=False)}]}],
        })


if __name__ == "__main__":
    print(f"[openai-mock] escuchando en :8000 (modo {MODE})", flush=True)
    ThreadingHTTPServer(("0.0.0.0", 8000), Handler).serve_forever()
