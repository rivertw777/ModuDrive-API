#!/usr/bin/env python3
"""배포한 API에 로그인해 gateway 뒤의 서비스를 한 번씩 부른다. mail-service는 HTTP API가 없어 빠진다.

사용법: API_URL=... CLIENT_URL=... SMOKE_EMAIL=... SMOKE_PASSWORD=... SMOKE_DEVICE=... smoke.py
SMOKE_DEVICE는 메일 인증을 마친 __Host-device 쿠키 값이며, 없으면 로그인이 메일 인증에서 멈춘다."""
import hashlib, http.client, http.cookies, json, os, sys, time, urllib.error, urllib.request

ATTEMPTS = 3  # 로그인은 15분에 5번까지라 더 늘리면 429가 난다


class RateLimited(RuntimeError):
    pass


def call(method, path, cookies, body=None):
    request = urllib.request.Request(
        os.environ["API_URL"] + path, method=method,
        data=None if body is None else json.dumps(body).encode(),
        headers={"Origin": os.environ["CLIENT_URL"], "Content-Type": "application/json", "User-Agent": "smoke",
                 "Cookie": "; ".join(f"{k}={v}" for k, v in cookies.items())})
    try:
        with urllib.request.urlopen(request, timeout=20) as response:
            for header in response.headers.get_all("Set-Cookie") or []:
                cookies.update({k: m.value for k, m in http.cookies.SimpleCookie(header).items()})
            print(f"ok   {method} {path}")
            return json.load(response)
    except urllib.error.HTTPError as e:
        error = RateLimited if e.code == 429 else RuntimeError
        raise error(f"{method} {path}: {e.code} (trace {e.headers.get('X-Trace-Id')})") from e
    except (OSError, ValueError, http.client.HTTPException) as e:
        raise RuntimeError(f"{method} {path}: {e}") from e


def smoke():
    cookies = {"__Host-device": os.environ["SMOKE_DEVICE"]}
    # 로그인 횟수 제한과 기기 쿠키 만료는 배포 문제가 아니므로 실패로 끝내 배포를 되돌리지 않는다
    try:
        login = call("POST", "/api/v1/auth/login", cookies,
                     {"email": os.environ["SMOKE_EMAIL"], "password": os.environ["SMOKE_PASSWORD"]})
    except RateLimited:
        print("::warning::The smoke account is rate limited — file, storage and notification were not checked")
        return
    if login["data"]["verificationRequired"]:
        print("::warning::SMOKE_DEVICE is no longer verified — file, storage and notification were not checked")
        return
    call("GET", "/api/v1/member/find", cookies)
    call("GET", "/api/v1/directories?path=/", cookies)
    call("GET", "/api/v1/notifications?size=1", cookies)
    call("POST", "/api/v1/storage/blocks/upload-urls", cookies,
         {"blocks": [{"hash": hashlib.sha256(b"smoke").hexdigest(), "size": 5}]})
    call("POST", "/api/v1/auth/logout", cookies)


if not all(os.environ.get(k) for k in ("SMOKE_EMAIL", "SMOKE_PASSWORD", "SMOKE_DEVICE")):
    print("::warning::SMOKE_EMAIL, SMOKE_PASSWORD or SMOKE_DEVICE is not set — smoke test skipped")
    sys.exit(0)
for attempt in range(1, ATTEMPTS + 1):
    try:
        smoke()
        break
    except RuntimeError as e:
        print(f"attempt {attempt}: {e}")
        if attempt == ATTEMPTS:
            sys.exit(f"::error::Smoke test failed: {e}")
        time.sleep(10)
