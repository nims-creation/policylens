"""Session for synthetic private API benchmarks. Never follow redirects with credentials."""
import json
import os
import time
from urllib.parse import urlsplit
from urllib.request import HTTPRedirectHandler, HTTPCookieProcessor, Request, build_opener


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, *args):
        return None


_client = build_opener(NoRedirect(), HTTPCookieProcessor())
_until = 0
_token = None


def urlopen(request, timeout):
    global _until, _token
    origin = os.getenv("POLICYLENS_BASE_URL", "http://127.0.0.1:8081").rstrip("/")
    url = urlsplit(origin)
    if not request.full_url.startswith(origin + "/api/") or url.path or url.username:
        raise ValueError("Expected a PolicyLens API request")
    if url.scheme != "https" and not (url.scheme == "http" and url.hostname in ("localhost", "127.0.0.1", "::1")):
        raise ValueError("Remote access requires HTTPS")
    if time.monotonic() >= _until:
        credentials = {"username": os.environ["POLICYLENS_API_USER"],
                       "password": os.environ["POLICYLENS_API_PASSWORD"]}
        with _client.open(origin + "/api/auth/csrf", timeout=timeout) as response:
            _token = json.load(response)["token"]
        login = Request(origin + "/api/auth/login", data=json.dumps(credentials).encode(),
                        headers={"Content-Type": "application/json", "X-CSRF-TOKEN": _token})
        with _client.open(login, timeout=timeout) as response:
            response.read()
        _until = time.monotonic() + 28 * 60
    request.add_header("X-CSRF-TOKEN", _token)
    return _client.open(request, timeout=timeout)
