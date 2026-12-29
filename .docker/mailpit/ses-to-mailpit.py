# LocalStack은 Ultimate 요금제에서만 SES 메일을 SMTP로 전달하므로 /_aws/ses를 폴링해 Mailpit으로 보낸다
import json, smtplib, time, urllib.error, urllib.request
from email.message import EmailMessage
from email.parser import BytesParser
from email.utils import getaddresses

SES_STORE = "http://localstack:4566/_aws/ses"
MAILPIT = ("mailpit", 1025)

# 메모리에만 두므로 이 컨테이너만 재시작하면 Mailpit에 메일이 중복된다
seen = set()


def envelope(m):
    """(sender, recipients, raw bytes) for a SendRawEmail or a SendEmail record."""
    if m.get("RawData"):
        raw = m["RawData"].encode()
        headers = BytesParser().parsebytes(raw, headersonly=True)
        rcpts = [a for _, a in getaddresses(headers.get_all("To", []) + headers.get_all("Cc", []))]
        return m.get("Source"), rcpts, raw
    msg = EmailMessage()
    msg["From"], msg["Subject"] = m["Source"], m.get("Subject", "")
    rcpts = m.get("Destination", {}).get("ToAddresses", [])
    msg["To"] = ", ".join(rcpts)
    body = m.get("Body", {})
    msg.set_content(body.get("text_part") or "")
    if body.get("html_part"):
        msg.add_alternative(body["html_part"], subtype="html")
    return m["Source"], rcpts, msg.as_bytes()


while True:
    try:
        with urllib.request.urlopen(SES_STORE, timeout=5) as r:
            messages = json.load(r)["messages"]
        for m in messages:
            if m["Id"] in seen:
                continue
            sender, rcpts, raw = envelope(m)
            with smtplib.SMTP(*MAILPIT, timeout=5) as smtp:
                smtp.sendmail(sender, rcpts, raw)
            seen.add(m["Id"])
            print(f"forwarded {m['Id']} to {rcpts}", flush=True)
    except urllib.error.HTTPError as e:
        if e.code != 404:  # SES가 첫 메일을 저장하기 전에는 404가 온다
            print(f"retrying: {e}", flush=True)
    except Exception as e:  # LocalStack이나 Mailpit이 아직 기동 중일 수 있어 다음 차례에 다시 시도한다
        print(f"retrying: {e}", flush=True)
    time.sleep(2)
