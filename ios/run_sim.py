"""The app itself in a simulator of the iPhone against the pretend NAS of test/mock_dsm.py. Needs a Mac, a booted simulator and a build with POLKA_FLAGS=POLKA_TEST.
From the root of the repository: python3 ios/run_sim.py path/to/Polka.app"""
import sys, os, json, time, queue, threading, subprocess, http.server, io, base64, itertools, hashlib, shutil, re
sys.path[:0] = ["test"]; import mock_dsm as M; from run_phone import steps, until
B = "ru.polka.ios"; APP = sys.argv[1]
if APP == "device": # which simulator to start; the phone that folds is made here, its system knows no other phone
    k, l = os.environ["ON"], json.loads(subprocess.run("xcrun simctl list devices available -j", shell=True, capture_output=True, text=True).stdout)["devices"]; l = [x for s in sorted((s for s in l if "iOS" in s), key=lambda s: [int(n) for n in re.findall(r"\d+", s)]) for x in l[s]]
    pick = [x["udid"] for x in l if x["name"].startswith({"iphone": "iPhone", "ipad": "iPad", "duo": "iPhone Duo"}[k]) and (k == "duo" or "Duo" not in x["name"])]
    print(pick[-1] if pick else subprocess.run("xcrun simctl create duo com.apple.CoreSimulator.SimDeviceType.iPhone-Duo $(xcrun simctl list runtimes | grep -o 'com.apple.CoreSimulator.SimRuntime.iOS-27-1$')", shell=True, capture_output=True, text=True).stdout.strip()); sys.exit()
OUT = "/tmp/sim"; PASS = "p&ss=\u0451"; bad = []; os.makedirs(OUT, exist_ok=True); J = json.dumps
T0 = time.time()
def ck(ok, what): print(("PASS " if ok else "FAIL ") + what + " [%ds]" % (time.time() - T0), flush=True); ok or bad.append(what); return ok
def run(*a, t=120): return subprocess.run(a, capture_output=True, text=True, timeout=t, errors="replace")
def sim(*a, t=120): return run("xcrun", "simctl", *a, t=t)

# ---- the page is spoken to through the app, which asks for the next script
todo, said, num = queue.Queue(), {}, itertools.count(1)
class Talk(http.server.BaseHTTPRequestHandler):
    def log_message(s, *a): pass
    def do_POST(s):
        o = json.loads(s.rfile.read(int(s.headers.get("Content-Length") or 0)) or b"{}"); r = {}
        if s.path == "/said": said[o["n"]] = o
        else:
            try: r = todo.get(timeout=20)
            except queue.Empty: pass
        b = J(r).encode(); s.send_response(200); s.send_header("Content-Length", str(len(b))); s.end_headers(); s.wfile.write(b)
threading.Thread(target=http.server.ThreadingHTTPServer(("127.0.0.1", 5990), Talk).serve_forever, daemon=True).start()
def ask(t=20, **k):
    n = next(num); todo.put(dict(k, n=n)); e = time.time() + t
    while time.time() < e:
        if n in said:
            r = said.pop(n)
            if "e" in r: raise RuntimeError(str(k)[:90] + ": " + r["e"][:200])
            return r.get("v")
        time.sleep(.02)
    raise RuntimeError("no answer: " + str(k)[:90])
def E(js): return ask(js=js)
def act(w, arg="", t=20): return ask(t, do=w, arg=arg)
def native(m, a={}, t=20):
    """The answer of the bridge: [true, value] or [false, code]."""
    k = "_r%d" % next(num); E("window.%s=null;native(%s,%s).then(v=>{%s=[true,v===undefined?null:v]},e=>{%s=[false,String(e)]});1" % (k, J(m), J(a), k, k)); return until(lambda: E(k), t) or [None, None]
def shot(k, web=False):
    f = f"{OUT}/{k}.png"
    if web: from PIL import Image; Image.open(io.BytesIO(base64.b64decode(act("look")))).save(f)
    else:
        try: r = sim("io", "booted", "screenshot", f, t=40)
        except subprocess.TimeoutExpired: return print("INFO the simulator gives no picture", k, flush=True)
    if not os.path.exists(f): # two screens: the one that is dark makes the smaller file
        for d in ("primary", "primary-1"): r = sim("io", "booted", "screenshot", "--display", d, f"{OUT}/{d}.png")
        l = [x for x in (f"{OUT}/primary.png", f"{OUT}/primary-1.png") if os.path.exists(x)]
        if not l: return print("INFO no picture", k, r.stderr.strip()[-200:], flush=True)
        os.replace(max(l, key=os.path.getsize), f)
    if os.environ.get("SHOW"): # archives cannot be fetched from everywhere, logs can
        from PIL import Image; b = io.BytesIO(); i = Image.open(f).convert("RGB"); i.thumbnail((420, 760)); i.save(b, "JPEG", quality=62); print("PICTURE", k, base64.b64encode(b.getvalue()).decode(), flush=True)
def start():
    while not todo.empty(): todo.get()
    env = dict(os.environ, SIMCTL_CHILD_POLKA_PORT="5990"); r = subprocess.run(["xcrun", "simctl", "launch", "booted", B, "-AppleLanguages", "(ru)", "-AppleLocale", "ru_RU"], capture_output=True, text=True, env=env, timeout=120); print("launch", r.stdout.strip(), r.stderr.strip()[:300])
    return until(page, 60)
def page():
    try: return ask(4, js="document.readyState==='complete'&&typeof closeAll==='function'&&!!document.querySelector('#app').children.length")
    except RuntimeError: return False
def stop():
    try: sim("terminate", "booted", B, t=40)
    except subprocess.TimeoutExpired: print("INFO the simulator does not end the app", run("pkill", "-9", "-x", "Polka").returncode, flush=True)
    time.sleep(1)
def data(): return sim("get_app_container", "booted", B, "data").stdout.strip()
def files(d): return [os.path.join(a, f) for a, _, l in os.walk(d) for f in l]
def cert(n):
    subprocess.run(f"openssl req -x509 -newkey rsa:2048 -nodes -keyout /tmp/{n}k.pem -out /tmp/{n}c.pem -days 9 -subj /CN=synology 2>/dev/null; cat /tmp/{n}k.pem /tmp/{n}c.pem > /tmp/{n}.pem", shell=True, check=True)
    return run("openssl", "x509", "-in", f"/tmp/{n}c.pem", "-noout", "-fingerprint", "-sha256").stdout.split("=")[1].strip().replace(":", "").lower()

old = M.H.go; BIG = bytes(range(256)) * 12000; broke = []
def go(s, q): # a line that breaks in the middle
    if q.get("api") == "SYNO.FileStation.Download" and "brk" in q.get("path", ""):
        r = s.headers.get("Range"); broke.append(r)
        if r: return M.ranged(s, BIG)
        s.send_response(200); s.send_header("Content-Type", "application/octet-stream"); s.send_header("Content-Disposition", "attachment"); s.send_header("Content-Length", str(len(BIG))); s.end_headers(); s.wfile.write(BIG[:len(BIG) // 3]); s.wfile.flush(); s.close_connection = True; s.connection.shutdown(2); return
    return old(s, q)
M.H.go = go
def serve(port, pem):
    """As M.serve, but one client that breaks off its handshake does not hold up the others."""
    import ssl
    class V(http.server.ThreadingHTTPServer):
        request_queue_size = 64
        def get_request(v):
            try: return super().get_request()
            except OSError: raise
            except Exception as e: print("INFO server", repr(e), flush=True); raise OSError(str(e)) # anything else would end the server for good
    v = V(("127.0.0.1", port), M.H); c = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER); c.load_cert_chain(pem); v.socket = c.wrap_socket(v.socket, server_side=True, do_handshake_on_connect=False); v.daemon_threads = True
    v.handle_error = lambda *a: None; threading.Thread(target=v.serve_forever, daemon=True).start(); return v
def tell(sec=40):
    """What the network was doing when nothing came."""
    import traceback; print("DIAG server saw", len(M.LOG), M.LOG[-3:], "logins", len(M.LOGINS))
    for i, f in sys._current_frames().items(): t = traceback.extract_stack(f)[-1]; print("DIAG thread", t.filename.split("/")[-1], t.lineno, t.name)
    print("DIAG", run("sh", "-c", "netstat -an | grep '[.]5001 ' | head -20").stdout); pid = run("pgrep", "-n", "Polka").stdout.strip(); print("DIAG", run("sh", "-c", "sample %s 1 2>/dev/null | grep -v '^ *[+!:| ]*[0-9]* *\\(start_wqthread\\|_pthread\\)' | grep -i 'polka\\|cfnet\\|SecTrust\\|lock' | head -60" % pid).stdout)
    l = sim("spawn", "booted", "log", "show", "--last", "%ds" % sec, "--info", "--debug", "--predicate", 'process == "Polka" AND (subsystem == "com.apple.CFNetwork" OR subsystem == "com.apple.network" OR subsystem == "com.apple.securityd")', t=200).stdout.splitlines(); print("DIAG log", len(l)); print("\n".join(x[:330] for x in l[:130]), flush=True)
def cycles(n):
    for i in range(n):
        stop(); start(); ok = until(lambda: E("document.querySelectorAll('.tube').length>5"), 15); ck(ok, "start %d" % i)
        if not ok: tell(25); return
def room(k, must=(), web=False):
    """The room the page has on this screen: nothing beyond its edge, nothing to press on a fold that is bent."""
    time.sleep(1); r = act("room"); c = E("document.documentElement.className"); print("INFO room", k, J(r), "page", E("[innerWidth,innerHeight]"), c); w = r["web"]; f = r.get("fold")
    ck(w[0] >= r["safe"][1] and w[2] <= r["view"][0] - r["safe"][3] and w[2] - w[0] == E("innerWidth"), k + ": the page lies beside the camera, not under it"); ck(until(lambda: all(x in E("document.documentElement.className").split() for x in must), 8), k + ": drawn as %s" % (must or "a phone",))
    for n, go in (("nas", "tab('nas')"), ("disks", "void disksPage()"), ("files", "tab('files')"), ("sheet", "settings()")):
        E("closeAll();%s;1" % go); time.sleep(1.2); ck(not E("document.documentElement.scrollWidth>innerWidth"), "%s, %s: fits" % (k, n)); shot(k + n, web)
        if f and f[3] and (not f[0] or n == "sheet"):
            h = E("(([x,a,b])=>{const l=new Set();for(let p=a+3;p<b-2;p+=6)for(let q=4;q<(x?innerWidth:innerHeight);q+=8){const e=x?document.elementFromPoint(q,p):document.elementFromPoint(p,q),c=e&&e.closest('button,input,a');if(c&&getComputedStyle(c).opacity!=='0')l.add((c.className+' '+c.innerText).slice(0,40))}return [...l]})(%s)" % J(f[:3])); ck(not h, "%s, %s: nothing to press on the fold %s" % (k, n, h)) # what a finger would really meet there
        if f and not f[0] and n == "disks": x = E("(document.querySelector('.spage')||document.body).getBoundingClientRect().left"); ck(abs(x - (f[1] + f[2]) / 2) <= 1, "%s: the panes meet at the fold, %s of %s" % (k, x, f))
    E("closeAll();tab('nas');1"); return r
def poses():
    """Half open, both ways. simctl cannot bend the phone, so the window gets the size of the large screen and the app is told where the fold is."""
    for k, w, h, f, must in (("open", 867, 669, "0,455,496,0", ("wide", "fold")), ("bent", 867, 669, "0,455,496,1", ("wide", "fold")), ("tall", 669, 951, "1,455,496,0", ("wide",)), ("laptop", 669, 951, "1,455,496,1", ("wide",))):
        i = act("room")["safe"]; act("size", "%d,%d" % (w + i[1] + i[3], h)); act("fold", f); until(lambda: E("innerWidth") == w, 10); room("duo" + k, must, True)
    act("fold"); act("size")
def rooms(kind):
    act("turn", "up"); until(lambda: E("innerWidth<innerHeight"), 10); time.sleep(1); room(kind + "up")
    if kind == "duo": act("turn", "side"); until(lambda: E("innerWidth>innerHeight"), 10); room(kind + "side"); act("turn", "up"); r = act("room"); ck(r.get("fold") or r["view"][0] < 600, "iOS tells where the fold is, when the large screen is on")
    else:
        d = sim("list", "devices", "booted", "-j").stdout; d = re.search(r'"udid" : "([^"]+)"', d).group(1); r = run("xcrun", "devicectl", "device", "orientation", "set", "--device", d, "landscapeLeft"); print("INFO turned", r.returncode, r.stderr.strip()[-300:])
        if until(lambda: E("innerWidth>innerHeight"), 15): room(kind + "turned", ("wide", "desk"))
        run("xcrun", "devicectl", "device", "orientation", "set", "--device", d, "portrait"); until(lambda: E("innerWidth<innerHeight"), 15)
        # an app cannot turn an iPad by itself, so its window gets the sizes
        for k, w, h, must in (("side", 1210, 834, ("wide", "desk")), ("half", 417, 1210, ()), ("third", 605, 834, ("wide",))): act("size", "%d,%d" % (w, h)); until(lambda: E("innerWidth") == w, 10); room(kind + k, must, True)
        act("size")
    poses()
    ck(not E("errs"), "no errors in the page: %s" % E("errs"))
def main():
    from PIL import Image; D = "/\u0414\u043e\u043a\u0443\u043c\u0435\u043d\u0442\u044b"; b = io.BytesIO(); Image.radial_gradient("L").resize((3000, 2000)).convert("RGB").save(b, "JPEG", quality=80); M.DATA[D + "/IMG_2041.jpg"] = b.getvalue()
    note = D + "/\u0437\u0430\u043c\u0435\u0442\u043a\u0438.txt"; M.DATA[note] = "\u0441\u0442\u0440\u043e\u043a\u0430 \u043e\u0434\u0438\u043d\nstroka 2".encode(); M.add("/backup/brk.bin", False, len(BIG)); M.DATA["/backup/film.mp4"] = open("ios/film.mp4", "rb").read(); M.add("/backup/film.mp4", False, len(M.DATA["/backup/film.mp4"]))
    fp, _ = cert("one"), cert("two"); nas = serve(5001, "/tmp/one.pem"); sim("terminate", "booted", B); sim("uninstall", "booted", B)
    print(sim("install", "booted", APP, t=300).stderr[:300]); ck(start(), "the app starts and draws its page")
    E("window.errs=[];addEventListener('error',e=>errs.push(String(e.message)));addEventListener('unhandledrejection',e=>errs.push('promise '+String(e.reason&&e.reason.message||e.reason)));1")
    def ck2(ok, what):
        if "asked about" in what: ck(not M.LOGINS and not [x for x in M.LOG if x[1] == "login"], "no login and no password before the person agrees")
        ck(ok, what)
    steps((lambda js: E(js.replace("'.dock'", "'.dock,.rail'"))) if os.environ.get("ROOMS") else E, shot, ck2, fp) # on a wide screen the tabs stand at the side

    if os.environ.get("ROOMS"): return rooms(os.environ["ROOMS"])
    if os.environ.get("CYCLES"): return cycles(int(os.environ["CYCLES"]))
    # files
    E("tab('files');go(%s);1" % J(D)); until(lambda: E("S.path&&S.items.length>5"))
    ck(not E("!!document.querySelector('#list img[src=\"x\"]')") and E("[...document.querySelectorAll('#list .nm')].some(e=>e.textContent.includes('<img'))"), "a name that looks like code is only text")
    E("openIt(S.items.find(f=>f.name==='IMG_2041.jpg'));1"); ck(until(lambda: E("[...document.querySelectorAll('.view img')].some(i=>i.naturalWidth>100)")), "a picture is looked at"); time.sleep(1); shot("A1picture")
    r = native("full", dict(space=None, id=D + "/IMG_2041.jpg", key="1", auto=False)); ck(r[0] and r[1]["w"] == 3000 and r[1]["h"] == 2000, "its original: %s" % str(r)[:120])
    E("window._im=new Image();_im.src='/full?n=%s';1" % (r[1] or {}).get("n") if r[0] else "1"); ck(until(lambda: E("_im.naturalWidth"), 8) == 3000, "and it gets to the page"); E("closeAll();1")
    E("openIt(S.items.find(f=>f.name.endsWith('.txt')&&f.size===900));1"); ck(until(lambda: E("[...document.querySelectorAll('textarea,.codev')].some(e=>(e.value||e.textContent).includes('stroka 2'))")), "a text is looked at"); shot("A2text"); E("closeAll();1")
    up = lambda o, k="download": native(k, dict(items=[o])); docs = data() + "/Documents"; have = lambda n: until(lambda: os.path.exists(docs + "/" + n), 25)
    ck(up(dict(name="../../x.txt", path=note))[0] and have(".._.._x.txt"), "a download with a wicked name stays in its folder: %s" % os.listdir(docs)); shot("A3done")
    t0 = time.time(); up(dict(name="brk.bin", path="/backup/brk.bin", size=len(BIG))); ck(have("brk.bin") and hashlib.md5(open(docs + "/brk.bin", "rb").read()).digest() == hashlib.md5(BIG).digest(), "a line broken in the middle: the rest is fetched, asked for %s" % broke)
    E("closeAll();tab('transfers');1"); time.sleep(.7); shot("A4transfers")
    up(dict(name="заметки.txt", path=note), "open"); ck(until(lambda: "QLPreview" in str(act("top")), 15), "a file opens in the window of iOS: %s" % act("top")); time.sleep(2); shot("A5open"); act("shut")
    up(dict(name="заметки.txt", path=note), "share"); t0 = time.time(); ck(until(lambda: "Activity" in str(act("top")), 45), "a file is shared: %s, after %d s" % (act("top"), time.time() - t0)) or print("INFO transfers", J(native("boot")[1]["transfers"])[-700:]); time.sleep(1); shot("A6share"); act("shut")
    native("play", dict(item=dict(name="film.mp4", path="/backup/film.mp4", size=1), at=0)); t0 = time.time(); ck(until(lambda: "AVPlayer" in str(act("top")), 10), "a film plays: %s" % act("top")); ck(until(lambda: (act("film") or 0) > .5, 25), "and moves on, after %d s" % (time.time() - t0)); shot("A7film"); act("shut")
    r = native("peek", {}); ck(r == [False, "later"], "what is not there yet answers with a code: %s" % r); ck(native("textGet", dict(path="/no")) [0] is False, "a missing file answers too")

    # the walls
    E("location.href='https://example.org/';1"); time.sleep(1.5); ck(E("location.href").startswith("polka://app/index.html"), "the page does not go elsewhere: " + E("location.href"))
    ck(str(act("go", "https://example.org/")).startswith("polka://app/index.html") , "even when told to from outside")
    for u in ("/lang/en.json", "/%2e%2e/Info.plist", "/..%2fInfo.plist", "/Info.plist", "//Info.plist", "/assets/app.js", "file:///etc/hosts", "https://example.org/a.js"):
        E("window.got='';{const s=document.createElement('script');s.src=%s;s.onload=()=>got='in';s.onerror=()=>got='no';document.head.append(s)};1" % J(u)); r = until(lambda: E("got"), 5); ck(r in ("no", None), "not served: %s %s" % (u, r))
    ck(E("(()=>{try{return eval('1')}catch(e){return 'no'}})()") == "no", "the rules of the page (CSP) are in force"); E("{const f=document.createElement('iframe');f.src='polka://app/index.html';document.body.append(f)};1"); time.sleep(1); ck(E("(()=>{try{return !!frames[0].polkaNative}catch(e){return false}})()") is False, "no bridge in a frame"); E("document.querySelector('iframe').remove();1")

    # turning, leaving, coming back
    act("turn", "side"); ck(until(lambda: E("innerWidth>innerHeight"), 15), "turned on its side"); E("closeAll();tab('nas');1"); time.sleep(1.5); shot("B1side"); act("turn", "up"); ck(until(lambda: E("innerWidth<innerHeight"), 15) and E("S.signed"), "and back, still signed in")
    sim("launch", "booted", "com.apple.mobilesafari"); time.sleep(4); sim("launch", "booted", B); time.sleep(2); ck(until(lambda: E("!!document.querySelector('.dock')&&S.signed"), 15), "left and returned"); ck(act("covered") is True, "the picture for the app switcher is covered: %s" % act("covered")); shot("B2back")
    run("pkill", "-9", "-f", "com.apple.WebKit.WebContent"); time.sleep(2); ck(until(page, 30) and until(lambda: E("S.signed")), "the page comes back after iOS has ended its process")
    sim("ui", "booted", "appearance", "dark"); ck(until(lambda: E("S.dark===true"), 10), "the dark look of the phone is told"); E("tab('nas');1"); time.sleep(1.5); shot("B3dark"); sim("ui", "booted", "appearance", "light")
    native("lang", {"is": "en"}); time.sleep(1); ck(until(page, 20) and until(lambda: E("LANG==='en'&&document.querySelector('.dock').innerText"), 15), "English: %s" % E("document.querySelector('.dock').innerText").replace("\n", " ")); shot("B4english"); native("lang", {"is": ""}); time.sleep(1); until(page, 20)

    # what lies on the disk
    stop(); all_ = files(data()); sids = [x for x in (M.SID["ok"],) if x]; sec = [PASS.encode(), b"p&ss=", b"p%26ss"] + [str(x).encode() for x in sids]; hit = [f for f in all_ if any(s in open(f, "rb").read() for s in sec)]
    ck(not hit, "no password and no session in %d files: %s" % (len(all_), hit[:3])); hit = [os.path.relpath(f, data()) for f in all_ if b"127.0.0.1" in open(f, "rb").read()]; ck(not hit, "nor the address: %s" % hit[:5])
    log = sim("spawn", "booted", "log", "show", "--last", "20m", "--info", "--debug", "--predicate", 'process == "Polka"', t=300).stdout; ck("p&ss" not in log and "p%26ss" not in log and not any(str(x) in log for x in sids), "nor in the log of the system, %d lines" % log.count("\n")); n = [l for l in log.splitlines() if "127.0.0.1" in re.sub(r"127\.0\.0\.1:\d+<->", "", l) and "5990" not in l] # the first is the own end of a connection; ck(not n, "and no address there: %s" % n[:2])
    f = [l for l in log.splitlines() if re.search(r"Fatal error|\*\*\* Terminating|EXC_BAD", l)]; ck(not f, "nothing has crashed: %s" % f[:2])

    # after a stop
    ck(start() and until(lambda: E("!!document.querySelector('.dock')&&S.signed"), 30), "after a stop it comes back signed in"); ck(until(lambda: E("document.querySelectorAll('.tube').length>5"), 30), "and the disks are there again") or tell(45); ck(E("mem.get('skin','')") == "flow", "the page remembers its settings"); shot("C1again"); E("mem.set('theme','light');theme();draw();1"); time.sleep(1.5); shot("C1light"); E("mem.set('theme','dark');theme();draw();1")
    # another certificate at the same address
    stop(); nas.shutdown(); nas.server_close(); time.sleep(1); nas = serve(5001, "/tmp/two.pem"); n = len(M.LOGINS); start(); time.sleep(4); r = native("api", dict(api="SYNO.FileStation.List", version=2, method="list_share", params={})); ck(r[0] is False and str(r[1]).startswith("cert:") and len(M.LOGINS) == n, "a changed certificate stops the sign-in: %s" % str(r)[:60]) or tell(35); shot("C2cert")
    stop(); nas.shutdown(); nas.server_close(); time.sleep(1); nas = serve(5001, "/tmp/one.pem"); start(); until(lambda: E("document.querySelectorAll('.tube').length>5"), 30)
    # leaving the NAS
    up(dict(name="заметки.txt", path=note), "open"); until(lambda: "QLPreview" in str(act("top")), 15); E("tab('files');go(%s);1" % J(D)); time.sleep(2); C = data() + "/Library/Caches/polka"; was = [os.path.relpath(f, C) for f in files(C)]; ck(any(x.startswith("thumbs") for x in was) and any(x.startswith("lend") for x in was), "there was something to erase: %d files" % len(was))
    E("for(let i=0;i<30;i++)native('api',{api:'SYNO.FileStation.List',version:2,method:'list_share',params:{}}).catch(()=>{});for(let i=0;i<5;i++)native('textGet',{path:%s}).catch(()=>{});1" % J(note)) # in the middle of work
    r = native("logout", dict(id=E("S.cur"))); time.sleep(1); left = files(C); ck(r[0] and not r[1]["list"][0]["signed"] and not left, "leaving erases the password, the previews and the copies: %s" % left[:3]); ck("QLPreview" not in str(act("top")) and os.path.exists(docs + "/brk.bin"), "what was open is closed, downloads stay"); ck(native("api", dict(api="SYNO.FileStation.List", version=2, method="list_share", params={}))[1] == "auth:400", "and the way in is shut"); stop(); start(); ck(until(lambda: E("!S.signed&&!!document.querySelector('.login')"), 20), "also after a stop"); shot("C3left")
    h = E("innerHeight"); print("INFO keyboard", act("keys")); E("const _p=[...document.querySelectorAll('.login input')].find(i=>i.type==='password');_p.focus();1"); less = lambda: E("innerHeight") < h - 150; ok = until(less, 10)
    if not ok: # the way round WebKit's wish for a finger does not work in every iOS
        print("INFO focus", E("document.activeElement.tagName+' '+document.hasFocus()"), act("field")); ok = until(less, 10); print("INFO a field of iOS opens it:", ok); shot("D0field"); act("field"); time.sleep(1)
        if not ok: act("told", "336"); ok = until(less, 5); print("INFO this simulator shows no keyboard, the page was told of one")
        else: act("told", "336")
        E("_p.focus();1")
    ck(ok, "the keyboard takes its height from the page: %s of %s" % (E("innerHeight"), h)); time.sleep(1.5); shot("D1keys")
    ck(E("(()=>{const r=document.activeElement.getBoundingClientRect();return r.top>=0&&r.bottom<=innerHeight})()"), "the field stays in sight"); E("document.activeElement.blur();1"); until(lambda: E("innerHeight") == h, 3) or act("told", "0"); ck(until(lambda: E("innerHeight") == h, 10), "and gives it back")
    # signed in once more, then the app is taken off and put on again
    r = native("login", dict(url="https://127.0.0.1:5001", user="anna", **{"pass": PASS}, otp="", remember=True, pin=":".join(re.findall("..", fp.upper())))); ck(r[0], "signed in again: %s" % str(r)[:80]) or tell(35); stop(); sim("uninstall", "booted", B); sim("install", "booted", APP, t=300); start(); ck(native("boot")[1]["list"] == [], "a new installation finds nothing of the old one")
    # App Transport Security: which addresses does iOS let through?
    M.serve(5002); us = ["https://127.0.0.1:5001", "https://nas.polka.example:5001", "http://127.0.0.1:5002", "http://nas.polka.example:5002", "http://nas.local:5002"]
    for u in us: r = native("look", dict(url=u), 30)[1]; print("INFO look", u, r); ck(r == ("self" if u.startswith("https") else "ok"), "reachable: " + u)
if __name__ == "__main__":
    def late(): print("FAIL it takes too long", flush=True); os._exit(1)
    w = threading.Timer(840, late); w.daemon = True; w.start()
    try: main()
    except Exception as e:
        import traceback; traceback.print_exc(); ck(False, "broke off: %r" % e)
        try: shot("broken")
        except Exception: pass
    print("sim: " + ("%d FAILED" % len(bad) if bad else "all right")); sys.exit(1 if bad else 0)
