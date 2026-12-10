"""The badge ImbaTok gives out with ImbaTok Chat: "Выжил в ImbaTok Chat".

A person asks ImbaTok Chat for a code in its settings and types it into ImbaTok. ImbaTok Chat, on this
same machine, says whether the code is real and its account a personal one that has earned enough
there with its posts; the badge is given here only when it says yes. Channels and bots never get it:
ImbaTok Chat refuses them. The key the two share is a file only root can read.
"""
import json
import os
import re
import time
import urllib.error
import urllib.request

BADGE = "imbachat"
CHAT = os.environ.get("IMBATOK_CHAT_URL", "http://127.0.0.1:8093")
KEY = os.environ.get("IMBATOK_CHAT_KEY", "/opt/imbachat/imbatok.key")
CODE = re.compile(r"^[A-Za-z0-9]{6}$")

#: the badge as the table of badges holds it, added the first time the server starts with this
BADGE_ROW = {
    "id": BADGE, "colour": "1C6B4F", "image": "imbachat.png",
    "title": "ImbaTok Chat", "title_ru": "Выжил в ImbaTok Chat", "title_uk": "Вижив у ImbaTok Chat",
    "text": "survived ImbaTok Chat: signed up to the worst social network in the world and even wrote something there",
    "text_ru": "выжил в ImbaTok Chat: зарегистрировался в худшей соцсети на свете и даже что-то там написал",
    "text_uk": "вижив у ImbaTok Chat: зареєструвався в найгіршій соцмережі на світі й навіть щось там написав",
    "button": "Got it", "claimable": 0,
}


def prepare(db):
    if not db.execute("SELECT 1 FROM badge WHERE id = ?", (BADGE,)).fetchone():
        keys = sorted(BADGE_ROW)
        db.execute("INSERT INTO badge (%s) VALUES (%s)" % (", ".join(keys), ",".join("?" * len(keys))),
                   [BADGE_ROW[key] for key in keys])


def ask(code, uid):
    """What ImbaTok Chat says about a code: (ok, what to tell the person)."""
    try:
        with open(KEY, encoding="utf-8") as handle:
            key = handle.read().strip()
    except OSError:
        return False, "ImbaTok Chat сейчас не отвечает"
    request = urllib.request.Request(CHAT + "/internal/imbatok-claim", method="POST",
                                     data=json.dumps({"code": code.upper(), "uid": uid}).encode(),
                                     headers={"Content-Type": "application/json", "X-Internal-Key": key})
    try:
        with urllib.request.urlopen(request, timeout=10) as answer:
            said = json.loads(answer.read())
            return True, "@" + str(said.get("nick", ""))
    except urllib.error.HTTPError as refused:
        try:
            return False, json.loads(refused.read()).get("error") or "ImbaTok Chat не принял код"
        except ValueError:
            return False, "ImbaTok Chat не принял код"
    except (OSError, ValueError):
        return False, "ImbaTok Chat сейчас не отвечает"


def claim(db, uid, body):
    """The code from ImbaTok Chat, for an account that has proved itself; the badge if ImbaTok Chat says yes."""
    code = body.get("code")
    if not isinstance(code, str) or not CODE.match(code.strip()):
        return 400, {"error": "Код из 6 букв и цифр, его показывает ImbaTok Chat в настройках аккаунта"}
    ok, said = ask(code.strip(), uid)
    if not ok:
        return 409, {"error": said}
    db.execute("INSERT OR IGNORE INTO held (uid, badge, given_at) VALUES (?, ?, ?)", (uid, BADGE, int(time.time())))
    db.commit()
    return 200, {"chat": said}
